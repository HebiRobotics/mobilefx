// iOS natives of SoundClip, linked into the image. All sounds play through one AVAudioEngine with MAX_VOICES voices.
// A voice is a player node, a mixer for its volume and pan, and a varispeed for its rate. The varispeed changes the
// pitch with the rate, like SoundPool. Effect nodes cannot set the volume and pan of the next mixer, so each voice has
// a separate mixer.
// A load converts the sound to one format, and the voices are connected once in that format. The engine and the
// voices are only used on one serial queue. A load sets the Ambient category if the session still has the system
// default. A category set by the app or another module is kept. The functions are called on threads of the app, which
// have no autorelease pool.
@import AVFoundation;

// the same as the SoundPool on Android
#define MAX_VOICES 16

// A load may run before the engine exists, so the rate is fixed. The main mixer converts it to the rate of the output
#define SAMPLE_RATE 48000

@interface MobileSoundVoice : NSObject
@property (nonatomic, strong) AVAudioPlayerNode *player;
@property (nonatomic, strong) AVAudioUnitVarispeed *varispeed;
// 0 while idle
@property (nonatomic) int sound;
@property (nonatomic) int priority;
// the number of the latest play of the voice. Plays are counted across all voices, so a lower number is an older play
@property (nonatomic) unsigned long long play;
@end

@implementation MobileSoundVoice
@end

// Only used on the queue
static NSMutableDictionary<NSNumber *, AVAudioPCMBuffer *> *sounds = nil;
static int lastSound = 0;
static AVAudioEngine *engine = nil;
static NSMutableArray<MobileSoundVoice *> *voices = nil;
static unsigned long long lastPlay = 0;

static dispatch_queue_t sound_queue(void) {
    static dispatch_queue_t queue;
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        queue = dispatch_queue_create("us.hebi.mobile.sound_clip", DISPATCH_QUEUE_SERIAL);
    });
    return queue;
}

// Float, non-interleaved, stereo. Every sound and every voice connection has this format
static AVAudioFormat *voice_format(void) {
    return [[AVAudioFormat alloc] initStandardFormatWithSampleRate:SAMPLE_RATE channels:2];
}

// Ambient is silenced by the silent switch and mixes with audio from other apps. SoloAmbient is the system default
static void use_ambient_session(void) {
    AVAudioSession *session = [AVAudioSession sharedInstance];
    if (![session.category isEqualToString:AVAudioSessionCategorySoloAmbient]) {
        return;
    }
    NSError *error = nil;
    if (![session setCategory:AVAudioSessionCategoryAmbient error:&error]) {
        NSLog(@"SoundClip: the session kept its category: %@", error);
    }
}

// Returns nil if the file cannot be read
static AVAudioPCMBuffer *read_file(NSString *path) {
    NSError *error = nil;
    AVAudioFile *file = [[AVAudioFile alloc] initForReading:[NSURL fileURLWithPath:path] error:&error];
    if (file == nil) {
        NSLog(@"SoundClip: cannot open %@: %@", path, error);
        return nil;
    }
    if (file.length <= 0 || file.length > UINT32_MAX) {
        NSLog(@"SoundClip: %@ has %lld frames", path, file.length);
        return nil;
    }
    AVAudioPCMBuffer *buffer = [[AVAudioPCMBuffer alloc] initWithPCMFormat:file.processingFormat frameCapacity:(AVAudioFrameCount) file.length];
    if (buffer == nil) {
        NSLog(@"SoundClip: no buffer for %@ in %@", path, file.processingFormat);
        return nil;
    }
    if (![file readIntoBuffer:buffer error:&error]) {
        NSLog(@"SoundClip: cannot read %@: %@", path, error);
        return nil;
    }
    if (buffer.frameLength == 0) {
        NSLog(@"SoundClip: %@ has no frames", path);
        return nil;
    }
    return buffer;
}

// Returns the sound in the voices' format, or nil if it cannot be converted
static AVAudioPCMBuffer *convert(AVAudioPCMBuffer *input) {
    AVAudioFormat *format = voice_format();
    if ([input.format isEqual:format]) {
        return input;
    }
    AVAudioConverter *converter = [[AVAudioConverter alloc] initFromFormat:input.format toFormat:format];
    if (converter == nil) {
        NSLog(@"SoundClip: no conversion from %@", input.format);
        return nil;
    }
    // mono goes to both channels, and more than 2 channels are mixed down instead of dropped
    if (input.format.channelCount == 1) {
        converter.channelMap = @[@0, @0];
    }
    converter.downmix = YES;
    // room for the frames the resampler adds at the end
    double frames = ceil(input.frameLength * format.sampleRate / input.format.sampleRate) + 1024;
    AVAudioPCMBuffer *output = [[AVAudioPCMBuffer alloc] initWithPCMFormat:format frameCapacity:(AVAudioFrameCount) frames];
    __block BOOL given = NO;
    NSError *error = nil;
    AVAudioConverterOutputStatus status = [converter convertToBuffer:output error:&error
            withInputFromBlock:^AVAudioBuffer *(AVAudioPacketCount count, AVAudioConverterInputStatus *inputStatus) {
        if (given) {
            *inputStatus = AVAudioConverterInputStatus_EndOfStream;
            return nil;
        }
        given = YES;
        *inputStatus = AVAudioConverterInputStatus_HaveData;
        return input;
    }];
    if (status == AVAudioConverterOutputStatus_Error) {
        NSLog(@"SoundClip: cannot convert from %@: %@", input.format, error);
        return nil;
    }
    return output;
}

// Decodes the file on the calling thread. Returns a handle starting at 1, or 0 if the file cannot be decoded
int mobile_sound_clip_load(const char *path) {
    @autoreleasepool {
        AVAudioPCMBuffer *read = read_file([NSString stringWithUTF8String:path]);
        AVAudioPCMBuffer *buffer = read == nil ? nil : convert(read);
        if (buffer == nil) {
            return 0;
        }
        __block int sound = 0;
        dispatch_sync(sound_queue(), ^{
            use_ambient_session();
            if (sounds == nil) {
                sounds = [NSMutableDictionary dictionary];
            }
            sound = ++lastSound;
            sounds[@(sound)] = buffer;
        });
        return sound;
    }
}

// Stopping drops the scheduled buffers and calls their completion handlers. The handlers ignore a voice that plays again
static void stop_voice(MobileSoundVoice *voice) {
    voice.sound = 0;
    [voice.player stop];
}

// The engine stops itself when the output changes, and the session stops it for an interruption. Both cut off the
// voices. The next play starts the engine again
static void stop_all_voices(void) {
    for (MobileSoundVoice *voice in voices) {
        if (voice.sound != 0) {
            stop_voice(voice);
        }
    }
}

static void create_engine(void) {
    engine = [[AVAudioEngine alloc] init];
    // creates the main mixer and connects it to the output
    [engine mainMixerNode];
    voices = [NSMutableArray array];
    NSNotificationCenter *center = [NSNotificationCenter defaultCenter];
    [center addObserverForName:AVAudioEngineConfigurationChangeNotification object:engine queue:nil
                    usingBlock:^(NSNotification *notification) {
        dispatch_async(sound_queue(), ^{
            @autoreleasepool {
                stop_all_voices();
            }
        });
    }];
    [center addObserverForName:AVAudioSessionInterruptionNotification object:[AVAudioSession sharedInstance] queue:nil
                    usingBlock:^(NSNotification *notification) {
        NSNumber *type = notification.userInfo[AVAudioSessionInterruptionTypeKey];
        if (type.unsignedIntegerValue != AVAudioSessionInterruptionTypeBegan) {
            return;
        }
        dispatch_async(sound_queue(), ^{
            @autoreleasepool {
                stop_all_voices();
            }
        });
    }];
}

static MobileSoundVoice *new_voice(void) {
    MobileSoundVoice *voice = [[MobileSoundVoice alloc] init];
    voice.player = [[AVAudioPlayerNode alloc] init];
    voice.varispeed = [[AVAudioUnitVarispeed alloc] init];
    AVAudioMixerNode *mixer = [[AVAudioMixerNode alloc] init];
    [engine attachNode:voice.player];
    [engine attachNode:mixer];
    [engine attachNode:voice.varispeed];
    AVAudioFormat *format = voice_format();
    [engine connect:voice.player to:mixer format:format];
    [engine connect:mixer to:voice.varispeed format:format];
    [engine connect:voice.varispeed to:engine.mainMixerNode format:format];
    return voice;
}

// Returns an idle voice or a new one. When all voices are in use, it stops the voice with the lowest priority and
// returns it. If several have that priority, it takes the oldest one
static MobileSoundVoice *take_voice(void) {
    if (engine == nil) {
        create_engine();
    }
    MobileSoundVoice *lowest = nil;
    for (MobileSoundVoice *voice in voices) {
        if (voice.sound == 0) {
            return voice;
        }
        if (lowest == nil || voice.priority < lowest.priority || (voice.priority == lowest.priority && voice.play < lowest.play)) {
            lowest = voice;
        }
    }
    if (voices.count < MAX_VOICES) {
        MobileSoundVoice *voice = new_voice();
        [voices addObject:voice];
        return voice;
    }
    stop_voice(lowest);
    return lowest;
}

// The voice becomes idle when the last buffer has played. The handler does nothing if the voice has started another
// play by then
static void schedule(MobileSoundVoice *voice, AVAudioPCMBuffer *buffer, int loops) {
    __weak MobileSoundVoice *weakVoice = voice;
    unsigned long long play = voice.play;
    AVAudioPlayerNodeCompletionHandler played = ^(AVAudioPlayerNodeCompletionCallbackType type) {
        dispatch_async(sound_queue(), ^{
            @autoreleasepool {
                MobileSoundVoice *ended = weakVoice;
                if (ended.play == play) {
                    ended.sound = 0;
                }
            }
        });
    };
    if (loops < 0) {
        [voice.player scheduleBuffer:buffer atTime:nil options:AVAudioPlayerNodeBufferLoops
              completionCallbackType:AVAudioPlayerNodeCompletionDataPlayedBack completionHandler:played];
        return;
    }
    for (int i = 0; i < loops; i++) {
        [voice.player scheduleBuffer:buffer completionHandler:nil];
    }
    [voice.player scheduleBuffer:buffer atTime:nil options:0
          completionCallbackType:AVAudioPlayerNodeCompletionDataPlayedBack completionHandler:played];
}

// Returns right away. pan is -1..1, rate is 0.25..4, and loops of -1 plays until stop
void mobile_sound_clip_play(int sound, double volume, double pan, double rate, int loops, int priority) {
    dispatch_async(sound_queue(), ^{
        @autoreleasepool {
            AVAudioPCMBuffer *buffer = sounds[@(sound)];
            if (buffer == nil) {
                return;
            }
            // AVAudioEngine raises exceptions, for example when the output changes during these calls
            MobileSoundVoice *voice = nil;
            @try {
                voice = take_voice();
                if (!engine.isRunning) {
                    NSError *error = nil;
                    if (![engine startAndReturnError:&error]) {
                        NSLog(@"SoundClip: the engine did not start, sound %d did not play: %@", sound, error);
                        return;
                    }
                }
                voice.sound = sound;
                voice.priority = priority;
                voice.play = ++lastPlay;
                voice.player.volume = (float) volume;
                voice.player.pan = (float) pan;
                voice.varispeed.rate = (float) rate;
                schedule(voice, buffer, loops);
                [voice.player play];
            } @catch (NSException *exception) {
                NSLog(@"SoundClip: sound %d did not play: %@", sound, exception);
                voice.sound = 0;
            }
        }
    });
}

static void stop_sound(int sound) {
    for (MobileSoundVoice *voice in voices) {
        if (voice.sound == sound) {
            stop_voice(voice);
        }
    }
}

// Runs after the plays queued earlier
void mobile_sound_clip_stop(int sound) {
    dispatch_async(sound_queue(), ^{
        @autoreleasepool {
            stop_sound(sound);
        }
    });
}

// Whether a voice is playing. Plays queued earlier count
int mobile_sound_clip_is_playing(int sound) {
    __block int playing = 0;
    dispatch_sync(sound_queue(), ^{
        @autoreleasepool {
            for (MobileSoundVoice *voice in voices) {
                if (voice.sound == sound) {
                    playing = 1;
                    break;
                }
            }
        }
    });
    return playing;
}

// Stops the voices, then frees the sound
void mobile_sound_clip_unload(int sound) {
    dispatch_async(sound_queue(), ^{
        @autoreleasepool {
            stop_sound(sound);
            [sounds removeObjectForKey:@(sound)];
        }
    });
}
