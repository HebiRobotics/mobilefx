// iOS natives of the media player and view, linked into the image: an AVPlayer per player, whose observers call back
// into the image on the main thread, and an AVPlayerViewController per view.

#import <UIKit/UIKit.h>
#import <AVFoundation/AVFoundation.h>
#import <AVKit/AVKit.h>
#include <stdatomic.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobilefx_media_player_create and mobilefx_media_view_create
typedef void (*OnReady)(void *thread, void *handle, long long durationMs);
typedef void (*OnVideoSize)(void *thread, void *handle, int width, int height);
typedef void (*OnState)(void *thread, void *handle, int state);
typedef void (*OnTime)(void *thread, void *handle, long long positionMs);
typedef void (*OnBuffer)(void *thread, void *handle, long long bufferedMs);
typedef void (*OnEnd)(void *thread, void *handle);
typedef void (*OnError)(void *thread, void *handle, int type, const char *message);
typedef void (*OnUnregister)(void *thread, void *handle);
typedef void (*OnFullscreen)(void *thread, void *handle, int fullscreen);

// The upcalls of the player, in the order in which MediaPlayerUpcalls writes them: ready, video size, state, time,
// buffer, end, error, unregister
typedef struct {
    OnReady ready;
    OnVideoSize videoSize;
    OnState state;
    OnTime time;
    OnBuffer buffer;
    OnEnd end;
    OnError error;
    OnUnregister unregister;
} PlayerUpcalls;

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static PlayerUpcalls playerUpcalls;
static OnFullscreen onViewFullscreen;
static OnUnregister onViewUnregister;

// The KVO context of the players
static void *const OBSERVED = (void *) &OBSERVED;

// The KVO context of a controller that is waiting to enter the fullscreen
static void *const FULLSCREEN_PENDING = (void *) &FULLSCREEN_PENDING;

// The interval of the time upcalls while playing, same as in video_player
static const double TIME_INTERVAL_SECONDS = 0.1;

// The HTTP header fields of "Name: value" lines, empty for nil
static NSDictionary<NSString *, NSString *> *headerFieldsOf(NSString *lines) {
    NSMutableDictionary<NSString *, NSString *> *fields = [NSMutableDictionary dictionary];
    for (NSString *line in [lines componentsSeparatedByString:@"\n"]) {
        NSRange colon = [line rangeOfString:@": "];
        if (colon.location != NSNotFound && colon.location > 0) {
            fields[[line substringToIndex:colon.location]] = [line substringFromIndex:NSMaxRange(colon)];
        }
    }
    return fields;
}

// A time in milliseconds, -1 for an invalid or indefinite one
static long long millisOf(CMTime time) {
    return CMTIME_IS_NUMERIC(time) ? llround(CMTimeGetSeconds(time) * 1000) : -1;
}

// The MediaException.Type of an error, or of the first underlying error that has a type
static int errorType(NSError *error) {
    for (NSError *cause = error; cause != nil; cause = cause.userInfo[NSUnderlyingErrorKey]) {
        if ([cause.domain isEqualToString:NSURLErrorDomain]) {
            return 1;
        }
        if ([cause.domain isEqualToString:AVFoundationErrorDomain]) {
            switch (cause.code) {
                case AVErrorFileFormatNotRecognized:
                case AVErrorDecoderNotFound:
                case AVErrorFormatUnsupported:
                    return 2;
                case AVErrorFileFailedToParse:
                    return 3;
            }
        }
    }
    return 4;
}

// Main thread only: an AVPlayer and its observers, which close removes
@interface MobileFxMediaPlayer : NSObject
@property (nonatomic, readonly) void *handle;
@property (nonatomic, readonly) AVPlayer *player;
@property (nonatomic) int viewId;
@property (nonatomic) BOOL mixWithOthers;
- (void)seek:(long long)positionMs;
- (void)setLooping:(BOOL)looping;
- (void)close;
@end

// Main thread only: a view with an AVPlayerViewController that shows a player. The video is fitted, cropped, or
// stretched to the frame, and the bars around a fitted video have the background color. The controls of the platform
// show if they are turned on or while fullscreen. The view keeps one controller and switches the controls, like
// expo-video and react-native-video.
@interface MobileFxMediaView : UIView <AVPlayerViewControllerDelegate>
@property (nonatomic) int playerId;
@property (nonatomic) void *handle; // the handle of the image, passed by every upcall, NULL once closed
@end

// Main thread only: the view that is in fullscreen, and the view that enters once that fullscreen has ended
static __weak MobileFxMediaView *fullscreenView;
static __weak MobileFxMediaView *enterAfterEnd;

@implementation MobileFxMediaView {
    AVPlayer *_player;
    AVPlayerViewController *_controller; // nil once closed
    BOOL _controlsShown;
    BOOL _fullscreenPending;
    BOOL _fullscreen;
}

- (instancetype)initWithFrame:(CGRect)frame {
    if ((self = [super initWithFrame:frame])) {
        _controller = [[AVPlayerViewController alloc] init];
        _controller.showsPlaybackControls = NO;
        // The controller publishes now-playing info and lock-screen commands by default. The player does not support
        // them
        _controller.updatesNowPlayingInfoCenter = NO;
        // VisionKit can highlight subjects in the video, which would take the touches
        if (@available(iOS 16.0, *)) {
            _controller.allowsVideoFrameAnalysis = NO;
        }
        _controller.videoGravity = AVLayerVideoGravityResize;
        _controller.view.frame = self.bounds;
        _controller.view.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
        _controller.delegate = self;
        [self addSubview:_controller.view];
        self.backgroundColor = UIColor.blackColor;
    }
    return self;
}

// A new player cancels a fullscreen that still waits for a frame of the old player
- (void)setPlayer:(AVPlayer *)player playerId:(int)playerId {
    [self cancelPendingFullscreen];
    _player = player;
    _playerId = playerId;
    _controller.player = player;
}

- (void)setVideoGravity:(AVLayerVideoGravity)gravity {
    _controller.videoGravity = gravity;
}

- (void)setBackgroundColor:(UIColor *)color {
    [super setBackgroundColor:color];
    _controller.view.backgroundColor = color;
}

// Turning the controls off during fullscreen applies once the fullscreen ends
- (void)setControlsShown:(BOOL)shown {
    _controlsShown = shown;
    _controller.showsPlaybackControls = _controlsShown || _fullscreen;
}

// Releases the controller. A fullscreen ends without an animation first, because it would outlive the removed
// controller.
- (void)removeController {
    [self cancelPendingFullscreen];
    AVPlayerViewController *controller = _controller;
    if (controller == nil) {
        return;
    }
    [self exitFullscreenAnimated:NO];
    _controller = nil;
    [controller willMoveToParentViewController:nil];
    [controller.view removeFromSuperview];
    [controller removeFromParentViewController];
    controller.player = nil;
}

- (void)exitFullscreenAnimated:(BOOL)animated {
    SEL exit = NSSelectorFromString(@"exitFullScreenAnimated:completionHandler:");
    if (_fullscreen && [_controller respondsToSelector:exit]) {
        ((void (*)(id, SEL, BOOL, id)) [_controller methodForSelector:exit])(_controller, exit, animated, nil);
    }
}

// Uses private selectors of the controller, like react-native-video and expo-video, and does nothing if they don't
// exist. The controls stay on until the fullscreen ends.
- (void)setFullscreen:(BOOL)fullscreen {
    SEL selector = NSSelectorFromString(fullscreen ? @"enterFullScreenAnimated:completionHandler:"
            : @"exitFullScreenAnimated:completionHandler:");
    if (![AVPlayerViewController instancesRespondToSelector:selector] || _controller == nil) {
        return;
    }
    if (!fullscreen) {
        [self cancelPendingFullscreen];
        if (!_fullscreen) {
            return;
        }
    } else if (_player == nil) {
        return; // nothing to show
    } else if (!_controller.readyForDisplay) {
        // A controller can only enter once it shows a frame, which is some frames after it gets the player
        if (!_fullscreenPending) {
            _fullscreenPending = YES;
            [_controller addObserver:self forKeyPath:@"readyForDisplay" options:0 context:FULLSCREEN_PENDING];
        }
        return;
    } else if (fullscreenView != nil && fullscreenView != self) {
        // Only one view can be in fullscreen, as on Android. The fullscreen of the other view has to end first, because
        // UIKit drops a presentation that starts while a dismissal runs.
        enterAfterEnd = self;
        [fullscreenView exitFullscreenAnimated:YES];
        return;
    } else {
        _controller.showsPlaybackControls = YES;
    }
    ((void (*)(id, SEL, BOOL, id)) [_controller methodForSelector:selector])(_controller, selector, YES, nil);
}

- (void)cancelPendingFullscreen {
    if (enterAfterEnd == self) {
        enterAfterEnd = nil;
    }
    if (_fullscreenPending) {
        _fullscreenPending = NO;
        [_controller removeObserver:self forKeyPath:@"readyForDisplay" context:FULLSCREEN_PENDING];
    }
}

- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change
                       context:(void *)context {
    if (context != FULLSCREEN_PENDING) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        if (self->_fullscreenPending && self->_controller == object && self->_controller.readyForDisplay) {
            [self cancelPendingFullscreen];
            [self setFullscreen:YES];
        }
    });
}

// The image gets the enter right away, and it is taken back if the user cancels it. The end is only sent once it has
// completed, because a pinch out or a swipe down can still be canceled.
- (void)playerViewController:(AVPlayerViewController *)playerViewController
        willBeginFullScreenPresentationWithAnimationCoordinator:(id<UIViewControllerTransitionCoordinator>)coordinator {
    [self sendFullscreen:YES];
    [coordinator animateAlongsideTransition:nil completion:^(id<UIViewControllerTransitionCoordinatorContext> context) {
        if (context.isCancelled) {
            [self sendFullscreen:NO];
        }
    }];
}

- (void)playerViewController:(AVPlayerViewController *)playerViewController
        willEndFullScreenPresentationWithAnimationCoordinator:(id<UIViewControllerTransitionCoordinator>)coordinator {
    [coordinator animateAlongsideTransition:nil completion:^(id<UIViewControllerTransitionCoordinatorContext> context) {
        if (!context.isCancelled) {
            [self sendFullscreen:NO];
        }
    }];
}

- (void)sendFullscreen:(BOOL)fullscreen {
    _fullscreen = fullscreen;
    if (fullscreen) {
        fullscreenView = self;
    } else if (fullscreenView == self) {
        fullscreenView = nil;
        MobileFxMediaView *next = enterAfterEnd;
        enterAfterEnd = nil;
        dispatch_async(dispatch_get_main_queue(), ^{
            [next setFullscreen:YES];
        });
    }
    _controller.showsPlaybackControls = _controlsShown || _fullscreen;
    void *thread = mobile_platform_thread();
    if (_handle != NULL && thread != NULL) {
        onViewFullscreen(thread, _handle, fullscreen ? 1 : 0);
    }
}

// Adds the controller to the nearest view controller that owns this view, or to the root view controller of the window
// if there is none. A removed view has no parent controller. The table of native views may move this view to another
// parent after it is created, so this runs again on every move.
- (void)updateParentController {
    if (_controller == nil) {
        return;
    }
    UIViewController *parent = nil;
    for (UIResponder *responder = self.nextResponder; responder != nil; responder = responder.nextResponder) {
        if ([responder isKindOfClass:UIViewController.class]) {
            parent = (UIViewController *) responder;
            break;
        }
    }
    if (parent == nil) {
        parent = self.window.rootViewController;
    }
    if (_controller.parentViewController == parent) {
        return;
    }
    if (_controller.parentViewController != nil) {
        [_controller willMoveToParentViewController:nil];
        [_controller removeFromParentViewController];
    }
    if (parent != nil) {
        [parent addChildViewController:_controller];
        [_controller didMoveToParentViewController:parent];
    }
}

- (void)didMoveToSuperview {
    [super didMoveToSuperview];
    [self updateParentController];
}

- (void)didMoveToWindow {
    [super didMoveToWindow];
    [self updateParentController];
}

@end

// The media view of an id, nil for no view, a view of another kind, or once closed
static MobileFxMediaView *viewOf(int viewId) {
    UIView *view = viewId == 0 ? nil : mobile_platform_native_view_get(viewId);
    return [view isKindOfClass:MobileFxMediaView.class] ? (MobileFxMediaView *) view : nil;
}

// Main thread only, by player id
static NSMutableDictionary<NSNumber *, MobileFxMediaPlayer *> *players;

// Main thread only, by player id: the handle of each player until it closes, including players with an invalid URL
static NSMutableDictionary<NSNumber *, NSValue *> *handles;

// Main thread only: the last applied Playback category, 1 when mixing with other apps, 0 when not, -1 before the first
// play
static int playbackMix = -1;

// The id of the player that was created last. Ids start at 1, because 0 means that there is no native player
static atomic_int lastPlayer;

// The player of an id, nil for none and once closed
static MobileFxMediaPlayer *playerOf(int playerId) {
    return players[@(playerId)];
}

// Main thread only: the session is shared by the whole app, so it only mixes if every playing player does, including
// the player that is about to start
static void updatePlaybackCategory(MobileFxMediaPlayer *starting) {
    int mix = 1;
    for (MobileFxMediaPlayer *mediaPlayer in players.allValues) {
        if ((mediaPlayer == starting || mediaPlayer.player.rate != 0) && !mediaPlayer.mixWithOthers) {
            mix = 0;
            break;
        }
    }
    if (mix == playbackMix) {
        return;
    }
    playbackMix = mix;
    AVAudioSessionCategoryOptions options = mix ? AVAudioSessionCategoryOptionMixWithOthers : 0;
    [AVAudioSession.sharedInstance setCategory:AVAudioSessionCategoryPlayback withOptions:options error:nil];
}

@implementation MobileFxMediaPlayer {
    AVPlayerItem *_item;
    id _timeObserver;
    id _endObserver;
    id _failObserver;
    id _foregroundObserver;
    BOOL _looping;
    BOOL _ready;
    BOOL _failed;
    BOOL _closed;
    int _state;
    CGSize _videoSize;
    long long _buffered;
}

- (instancetype)initWithHandle:(void *)handle url:(NSURL *)url headers:(NSDictionary<NSString *, NSString *> *)headers {
    if ((self = [super init])) {
        _handle = handle;
        if (headers.count == 0) {
            _item = [AVPlayerItem playerItemWithURL:url];
        } else {
            // Not a public constant, but the key used by expo-video, react-native-video, and Flutter's video_player.
            // The only public way to send headers is a resource loader delegate
            AVURLAsset *asset = [AVURLAsset URLAssetWithURL:url options:@{@"AVURLAssetHTTPHeaderFieldsKey": headers}];
            _item = [AVPlayerItem playerItemWithAsset:asset];
        }
        _player = [AVPlayer playerWithPlayerItem:_item];
        _player.actionAtItemEnd = AVPlayerActionAtItemEndPause;
        _buffered = -1;
        [_item addObserver:self forKeyPath:@"status" options:NSKeyValueObservingOptionInitial context:OBSERVED];
        [_item addObserver:self forKeyPath:@"presentationSize" options:0 context:OBSERVED];
        [_item addObserver:self forKeyPath:@"loadedTimeRanges" options:0 context:OBSERVED];
        [_player addObserver:self forKeyPath:@"timeControlStatus" options:0 context:OBSERVED];
        __weak MobileFxMediaPlayer *weakSelf = self;
        NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
        _endObserver = [center addObserverForName:AVPlayerItemDidPlayToEndTimeNotification object:_item
                queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            [weakSelf handleEnd];
        }];
        _failObserver = [center addObserverForName:AVPlayerItemFailedToPlayToEndTimeNotification object:_item
                queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            [weakSelf sendError:notification.userInfo[AVPlayerItemFailedToPlayToEndTimeErrorKey]];
        }];
        // The layer drops the picture in the background and comes back at the keyframe before a paused time, so seek to
        // the paused time again. The seek also sends the time, because the last time in the image may be from before
        // the pause took effect.
        _foregroundObserver = [center addObserverForName:UIApplicationWillEnterForegroundNotification object:nil
                queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            MobileFxMediaPlayer *player = weakSelf;
            if (player == nil || player->_item.status != AVPlayerItemStatusReadyToPlay || player->_player.rate != 0) {
                return;
            }
            long long position = millisOf(player->_player.currentTime);
            if (position >= 0) {
                [player seek:position];
            }
        }];
    }
    return self;
}

- (void)close {
    _closed = YES;
    [self removeTimeObserver];
    [_item removeObserver:self forKeyPath:@"status" context:OBSERVED];
    [_item removeObserver:self forKeyPath:@"presentationSize" context:OBSERVED];
    [_item removeObserver:self forKeyPath:@"loadedTimeRanges" context:OBSERVED];
    [_player removeObserver:self forKeyPath:@"timeControlStatus" context:OBSERVED];
    [NSNotificationCenter.defaultCenter removeObserver:_endObserver];
    [NSNotificationCenter.defaultCenter removeObserver:_failObserver];
    [NSNotificationCenter.defaultCenter removeObserver:_foregroundObserver];
    [viewOf(_viewId) setPlayer:nil playerId:0];
    _viewId = 0;
    [_player pause];
    [_player replaceCurrentItemWithPlayerItem:nil];
}

- (void)removeTimeObserver {
    if (_timeObserver != nil) {
        [_player removeTimeObserver:_timeObserver];
        _timeObserver = nil;
    }
}

// AVFoundation may change these on another thread, but the upcalls have to run on the main thread
- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change
                       context:(void *)context {
    if (context != OBSERVED) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }
    if (!NSThread.isMainThread) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self sendChange:keyPath];
        });
        return;
    }
    [self sendChange:keyPath];
}

- (void)sendChange:(NSString *)keyPath {
    void *thread = mobile_platform_thread();
    if (_closed || thread == NULL) {
        return;
    }
    if ([keyPath isEqualToString:@"status"]) {
        if (_item.status == AVPlayerItemStatusReadyToPlay && !_ready) {
            _ready = YES;
            [self sendVideoSize:thread];
            CMTime duration = _item.duration;
            playerUpcalls.ready(thread, _handle, CMTIME_IS_INDEFINITE(duration) ? -2 : millisOf(duration));
        } else if (_item.status == AVPlayerItemStatusFailed) {
            [self sendError:_item.error];
        }
    } else if ([keyPath isEqualToString:@"presentationSize"]) {
        [self sendVideoSize:thread];
    } else if ([keyPath isEqualToString:@"loadedTimeRanges"]) {
        [self sendBuffer:thread];
    } else {
        [self sendState:thread];
    }
}

// presentationSize is display oriented, 0 x 0 for audio and while unknown
- (void)sendVideoSize:(void *)thread {
    CGSize size = _item.presentationSize;
    if (size.width > 0 && size.height > 0 && !CGSizeEqualToSize(size, _videoSize)) {
        _videoSize = size;
        playerUpcalls.videoSize(thread, _handle, (int) lround(size.width), (int) lround(size.height));
    }
}

// The end of the loaded range that contains the current time, or the current time if no range contains it
- (void)sendBuffer:(void *)thread {
    CMTime now = _item.currentTime;
    CMTime end = now;
    for (NSValue *value in _item.loadedTimeRanges) {
        CMTimeRange range = value.CMTimeRangeValue;
        if (CMTimeRangeContainsTime(range, now) || CMTimeCompare(CMTimeRangeGetEnd(range), now) == 0) {
            end = CMTimeMaximum(end, CMTimeRangeGetEnd(range));
        }
    }
    long long buffered = millisOf(end);
    if (buffered >= 0 && buffered != _buffered) {
        _buffered = buffered;
        playerUpcalls.buffer(thread, _handle, buffered);
    }
}

// The periodic observer only exists while the player plays or waits to play, so a paused player does not call into the
// image
- (void)sendState:(void *)thread {
    AVPlayerTimeControlStatus status = _player.timeControlStatus;
    int state = status == AVPlayerTimeControlStatusPlaying ? 1
            : status == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate ? 2 : 0;
    if (state == _state) {
        return;
    }
    _state = state;
    if (state == 0) {
        [self removeTimeObserver];
        [self sendTime:thread];
    } else if (_timeObserver == nil) {
        __weak MobileFxMediaPlayer *weakSelf = self;
        _timeObserver = [_player addPeriodicTimeObserverForInterval:CMTimeMakeWithSeconds(TIME_INTERVAL_SECONDS,
                NSEC_PER_SEC) queue:dispatch_get_main_queue() usingBlock:^(CMTime time) {
            [weakSelf timeChanged];
        }];
    }
    playerUpcalls.state(thread, _handle, state);
}

- (void)timeChanged {
    void *thread = mobile_platform_thread();
    if (!_closed && _state == 1 && thread != NULL) {
        [self sendTime:thread];
    }
}

- (void)sendTime:(void *)thread {
    long long position = millisOf(_player.currentTime);
    if (position >= 0) {
        playerUpcalls.time(thread, _handle, position);
    }
}

// A seek with a completion handler raises an exception before the item is ready. AVPlayer applies a seek without a
// handler once the item is ready.
- (void)seek:(long long)positionMs {
    CMTime time = CMTimeMake(positionMs, 1000);
    if (_item.status != AVPlayerItemStatusReadyToPlay) {
        [_player seekToTime:time toleranceBefore:kCMTimeZero toleranceAfter:kCMTimeZero];
        return;
    }
    __weak MobileFxMediaPlayer *weakSelf = self;
    [_player seekToTime:time toleranceBefore:kCMTimeZero toleranceAfter:kCMTimeZero
            completionHandler:^(BOOL finished) {
        if (finished) {
            dispatch_async(dispatch_get_main_queue(), ^{
                [weakSelf sendTimeAfterSeek];
            });
        }
    }];
}

- (void)sendTimeAfterSeek {
    void *thread = mobile_platform_thread();
    if (!_closed && thread != NULL) {
        [self sendTime:thread];
    }
}

// Looping keeps the rate at the end, so the seek to zero continues to play without a pause
- (void)setLooping:(BOOL)looping {
    _looping = looping;
    _player.actionAtItemEnd = looping ? AVPlayerActionAtItemEndNone : AVPlayerActionAtItemEndPause;
}

- (void)handleEnd {
    void *thread = mobile_platform_thread();
    if (_closed || thread == NULL) {
        return;
    }
    [self sendTime:thread];
    playerUpcalls.end(thread, _handle);
    if (_looping) {
        [_player seekToTime:kCMTimeZero toleranceBefore:kCMTimeZero toleranceAfter:kCMTimeZero];
        [_player play];
    }
}

// Every error is fatal in the image, so only the first is sent
- (void)sendError:(NSError *)error {
    void *thread = mobile_platform_thread();
    if (_closed || _failed || thread == NULL) {
        return;
    }
    _failed = YES;
    NSString *message = error.localizedDescription ?: @"Playback failed";
    playerUpcalls.error(thread, _handle, errorType(error), mobile_platform_utf8(message));
}

@end

// Called by MediaPlayer from any thread: the id of a new paused player, which prepares on the main
// queue and calls back with handle. A URL that does not parse fails as inaccessible. The headers are "Name: value"
// lines, empty for none
int mobilefx_media_player_create(void *handle, const char *url, const char *headers, const PlayerUpcalls *upcalls) {
    playerUpcalls = *upcalls;
    NSString *string = mobile_platform_copy_string(url);
    NSDictionary<NSString *, NSString *> *headerFields = headerFieldsOf(mobile_platform_copy_string(headers));
    int playerId = atomic_fetch_add(&lastPlayer, 1) + 1;
    dispatch_async(dispatch_get_main_queue(), ^{
        if (handles == nil) {
            handles = [NSMutableDictionary dictionary];
        }
        handles[@(playerId)] = [NSValue valueWithPointer:handle];
        NSURL *parsed = string == nil ? nil : [NSURL URLWithString:string];
        if (parsed == nil) {
            void *thread = mobile_platform_thread();
            if (thread != NULL) {
                playerUpcalls.error(thread, handle, 1, "Invalid URL");
            }
            return;
        }
        if (players == nil) {
            players = [NSMutableDictionary dictionary];
        }
        players[@(playerId)] = [[MobileFxMediaPlayer alloc] initWithHandle:handle url:parsed headers:headerFields];
    });
    return playerId;
}

// Called by MediaPlayer.play from any thread. Plays at the last rate that was set. The app switches to the Playback
// category, because the ring switch silences the default category.
void mobilefx_media_player_play(int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMediaPlayer *mediaPlayer = playerOf(player);
        if (mediaPlayer == nil) {
            return;
        }
        updatePlaybackCategory(mediaPlayer);
        [mediaPlayer.player play];
    });
}

// Called by MediaPlayer.pause from any thread
void mobilefx_media_player_pause(int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player).player pause];
    });
}

// Called by MediaPlayer.seek from any thread, the position in milliseconds
void mobilefx_media_player_seek(int player, long long positionMs) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player) seek:positionMs];
    });
}

// Called by the rate of MediaPlayer from any thread. The rate applies right away while playing, otherwise at the next
// play. Setting AVPlayer.rate at rest would start the playback, so play uses the defaultRate.
void mobilefx_media_player_set_rate(int player, double rate) {
    dispatch_async(dispatch_get_main_queue(), ^{
        AVPlayer *avPlayer = playerOf(player).player;
        avPlayer.defaultRate = (float) rate;
        if (avPlayer.rate != 0) {
            avPlayer.rate = (float) rate;
        }
    });
}

// Called by the volume of MediaPlayer from any thread. The volume is between 0 and 1
void mobilefx_media_player_set_volume(int player, double volume) {
    dispatch_async(dispatch_get_main_queue(), ^{
        playerOf(player).player.volume = (float) volume;
    });
}

// Called by the looping property of MediaPlayer from any thread
void mobilefx_media_player_set_looping(int player, int looping) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player) setLooping:looping != 0];
    });
}

// Called by the mixWithOthers property of MediaPlayer from any thread. A change applies to the session at once while
// playing
void mobilefx_media_player_set_mix_with_others(int player, int mix) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMediaPlayer *mediaPlayer = playerOf(player);
        mediaPlayer.mixWithOthers = mix != 0;
        if (mediaPlayer.player.rate != 0) {
            updatePlaybackCategory(nil);
        }
    });
}

// Called by MediaPlayer.close from any thread: removes the observers, unbinds and releases the player,
// and ends with the unregister of its handle
void mobilefx_media_player_close(int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player) close];
        [players removeObjectForKey:@(player)];
        void *handle = handles[@(player)].pointerValue;
        [handles removeObjectForKey:@(player)];
        void *thread = mobile_platform_thread();
        if (handle != NULL && thread != NULL) {
            playerUpcalls.unregister(thread, handle);
        }
    });
}

// Called by MediaView from any thread: the id of a new view that calls back with handle. Closing the view removes the
// player, which continues to play audio, and ends with the unregister of handle.
int mobilefx_media_view_create(void *handle, OnFullscreen fullscreenUpcall, OnUnregister unregisterUpcall) {
    onViewFullscreen = fullscreenUpcall;
    onViewUnregister = unregisterUpcall;
    return mobile_platform_native_view_add(^UIView *{
        MobileFxMediaView *mediaView = [[MobileFxMediaView alloc] initWithFrame:CGRectZero];
        mediaView.handle = handle;
        return mediaView;
    }, ^(UIView *view) {
        MobileFxMediaView *mediaView = (MobileFxMediaView *) view;
        mediaView.handle = NULL;
        playerOf(mediaView.playerId).viewId = 0;
        [mediaView setPlayer:nil playerId:0];
        [mediaView removeController];
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            onViewUnregister(thread, handle);
        }
    });
}

// Called by the player of MediaView from any thread, 0 for none. A player can only be in one view, so it moves here if
// another view shows it.
void mobilefx_media_view_set_player(int view, int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMediaView *mediaView = viewOf(view);
        if (mediaView == nil) {
            return;
        }
        playerOf(mediaView.playerId).viewId = 0;
        [mediaView setPlayer:nil playerId:0];
        MobileFxMediaPlayer *mediaPlayer = playerOf(player);
        if (mediaPlayer != nil) {
            [viewOf(mediaPlayer.viewId) setPlayer:nil playerId:0];
            mediaPlayer.viewId = view;
            [mediaView setPlayer:mediaPlayer.player playerId:player];
        }
    });
}

// Called by MediaView from any thread: 0 fits a video of that size into the frame of the view, 1 crops it to fill the
// frame, and 2 stretches it. An unknown size of 0 by 0 also stretches. The layer itself only needs the mode.
void mobilefx_media_view_set_fit(int view, int mode, int width, int height) {
    dispatch_async(dispatch_get_main_queue(), ^{
        AVLayerVideoGravity gravity = AVLayerVideoGravityResize;
        if (width > 0 && height > 0 && mode == 0) {
            gravity = AVLayerVideoGravityResizeAspect;
        } else if (width > 0 && height > 0 && mode == 1) {
            gravity = AVLayerVideoGravityResizeAspectFill;
        }
        [viewOf(view) setVideoGravity:gravity];
    });
}

// Called by the controls of MediaView from any thread: turns the player controls of the platform on or off. They
// include fullscreen, picture in picture, AirPlay, and the caption menu, and are off by default.
void mobilefx_media_view_set_controls(int view, int shown) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [viewOf(view) setControlsShown:shown != 0];
    });
}

// From any thread: the color of the bars around a fitted video and of the view where no video shows
void mobilefx_media_view_set_bar_color(int view, int argb) {
    dispatch_async(dispatch_get_main_queue(), ^{
        viewOf(view).backgroundColor = [UIColor colorWithRed:((argb >> 16) & 0xFF) / 255.0
                green:((argb >> 8) & 0xFF) / 255.0 blue:(argb & 0xFF) / 255.0 alpha:((argb >> 24) & 0xFF) / 255.0];
    });
}

// Called by MediaView.enterFullScreen and exitFullScreen from the FX thread: 1 enters, 0 leaves
void mobilefx_media_view_set_fullscreen(int view, int fullscreen) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [viewOf(view) setFullscreen:fullscreen != 0];
    });
}
