// iOS natives of the media player and view, linked into the image: an AVPlayer per player, whose observers call back
// into the image on the main thread, and an AVPlayerViewController per view.

#import <UIKit/UIKit.h>
#import <AVFoundation/AVFoundation.h>
#import <AVKit/AVKit.h>
#include <stdatomic.h>
#include "mobile_platform.h"

// Entry points of the image, which mobilefx_media_player_create and mobilefx_media_view_create hand over
typedef void (*OnReady)(void *thread, void *handle, long long durationMs);
typedef void (*OnVideoSize)(void *thread, void *handle, int width, int height);
typedef void (*OnState)(void *thread, void *handle, int state);
typedef void (*OnTime)(void *thread, void *handle, long long positionMs);
typedef void (*OnBuffer)(void *thread, void *handle, long long bufferedMs);
typedef void (*OnEnd)(void *thread, void *handle);
typedef void (*OnError)(void *thread, void *handle, int type, const char *message);
typedef void (*OnUnregister)(void *thread, void *handle);
typedef void (*OnFullscreen)(void *thread, void *handle, int fullscreen);

// The player's upcalls in the order MediaPlayerUpcalls writes them: ready, video size, state, time, buffer, end,
// error, unregister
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

// Code addresses in the image, valid for the process, so keeping them past the return is no pointer the caller owns
static PlayerUpcalls playerUpcalls;
static OnFullscreen onViewFullscreen;
static OnUnregister onViewUnregister;

// The KVO context of the players
static void *const OBSERVED = (void *) &OBSERVED;

// The KVO context of a view's controller until it can enter the fullscreen
static void *const FULLSCREEN_PENDING = (void *) &FULLSCREEN_PENDING;

// The interval of the time upcalls while playing, video_player's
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

// MediaException.Type of an error or the first of its underlying errors that tells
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
@interface MobilefxMediaPlayer : NSObject
@property (nonatomic, readonly) void *handle;
@property (nonatomic, readonly) AVPlayer *player;
@property (nonatomic) int viewId;
@property (nonatomic) BOOL mixWithOthers;
- (void)seek:(long long)positionMs;
- (void)setLooping:(BOOL)looping;
- (void)close;
@end

// Main thread only: a view whose AVPlayerViewController shows a player fitted, cropped or stretched to its frame,
// with the bars around a fitted video in its background color, and the platform's controls while they are on or
// fullscreen. One controller for the view's life, as expo-video and react-native-video switch its controls
@interface MobilefxMediaView : UIView <AVPlayerViewControllerDelegate>
@property (nonatomic) int playerId;
@property (nonatomic) void *handle; // the image's, passed by every upcall, NULL once closed
@end

// Main thread only: the view whose fullscreen shows, and the one that enters once that fullscreen has ended
static __weak MobilefxMediaView *fullscreenView;
static __weak MobilefxMediaView *enterAfterEnd;

@implementation MobilefxMediaView {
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
        // The controller publishes now-playing info and lock-screen commands by default, which the player leaves out
        _controller.updatesNowPlayingInfoCenter = NO;
        // VisionKit's subject highlight over the video takes its touches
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

// A new player drops an enter that waits for the old one's frame
- (void)setPlayer:(AVPlayer *)player playerId:(int)playerId {
    [self endFullscreenPending];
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

// A switch off while fullscreen applies once it ends
- (void)setControlsShown:(BOOL)shown {
    _controlsShown = shown;
    _controller.showsPlaybackControls = _controlsShown || _fullscreen;
}

// Ends a fullscreen at once, as the controller's presentation outlives its removal, and releases the controller
- (void)removeController {
    [self endFullscreenPending];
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

// Fullscreen is the controller's private selectors, as in react-native-video and expo-video, and none without them,
// with the controls on until it ends
- (void)setFullscreen:(BOOL)fullscreen {
    SEL selector = NSSelectorFromString(fullscreen ? @"enterFullScreenAnimated:completionHandler:"
            : @"exitFullScreenAnimated:completionHandler:");
    if (![AVPlayerViewController instancesRespondToSelector:selector] || _controller == nil) {
        return;
    }
    if (!fullscreen) {
        [self endFullscreenPending];
        if (!_fullscreen) {
            return;
        }
    } else if (_player == nil) {
        return; // nothing to show
    } else if (!_controller.readyForDisplay) {
        // A controller enters only once it shows a frame, some frames after it gets the player
        if (!_fullscreenPending) {
            _fullscreenPending = YES;
            [_controller addObserver:self forKeyPath:@"readyForDisplay" options:0 context:FULLSCREEN_PENDING];
        }
        return;
    } else if (fullscreenView != nil && fullscreenView != self) {
        // One fullscreen at a time, as on Android: another view's ends first, as UIKit drops a presentation that
        // starts while a dismissal runs
        enterAfterEnd = self;
        [fullscreenView exitFullscreenAnimated:YES];
        return;
    } else {
        _controller.showsPlaybackControls = YES;
    }
    ((void (*)(id, SEL, BOOL, id)) [_controller methodForSelector:selector])(_controller, selector, YES, nil);
}

- (void)endFullscreenPending {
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
            [self endFullscreenPending];
            [self setFullscreen:YES];
        }
    });
}

// The image hears of the enter at once, taken back if it is cancelled, and of the end once it completed, as a pinch
// out or a swipe down can be cancelled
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
        MobilefxMediaView *next = enterAfterEnd;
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

// The controller is a child of the nearest view controller that owns this view, else of the window's root, and of
// none once removed. The views table may move this view to another parent after it is created
- (void)adoptController {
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
    [self adoptController];
}

- (void)didMoveToWindow {
    [super didMoveToWindow];
    [self adoptController];
}

@end

// The media view of an id, nil for none, another kind and once closed
static MobilefxMediaView *viewOf(int viewId) {
    UIView *view = viewId == 0 ? nil : mobile_platform_native_view_get(viewId);
    return [view isKindOfClass:MobilefxMediaView.class] ? (MobilefxMediaView *) view : nil;
}

// Main thread only, by player id
static NSMutableDictionary<NSNumber *, MobilefxMediaPlayer *> *players;

// Main thread only, by player id: the handle of each player until it closes, one whose URL failed too
static NSMutableDictionary<NSNumber *, NSValue *> *handles;

// Main thread only: the Playback category applied last, -1 before the first play, 1 when mixing with other apps
static int playbackMix = -1;

// The last player id, 0 = no native
static atomic_int lastPlayer;

// The player of an id, nil for none and once closed
static MobilefxMediaPlayer *playerOf(int playerId) {
    return players[@(playerId)];
}

// Main thread only: the session is app-wide, so it mixes only while every playing player does, the starting one too
static void updatePlaybackCategory(MobilefxMediaPlayer *starting) {
    int mix = 1;
    for (MobilefxMediaPlayer *mediaPlayer in players.allValues) {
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

@implementation MobilefxMediaPlayer {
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
            // Not a public constant, but the key expo-video, react-native-video and Flutter's video_player use; the only
            // public way to send headers is a resource loader delegate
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
        __weak MobilefxMediaPlayer *weakSelf = self;
        NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
        _endObserver = [center addObserverForName:AVPlayerItemDidPlayToEndTimeNotification object:_item
                queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            [weakSelf ended];
        }];
        _failObserver = [center addObserverForName:AVPlayerItemFailedToPlayToEndTimeNotification object:_item
                queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            [weakSelf fail:notification.userInfo[AVPlayerItemFailedToPlayToEndTimeErrorKey]];
        }];
        // The layer drops its picture in the background and comes back at the keyframe before a paused time. The seek
        // sends the time once done, which the image may have last seen before the pause took effect
        _foregroundObserver = [center addObserverForName:UIApplicationWillEnterForegroundNotification object:nil
                queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            MobilefxMediaPlayer *player = weakSelf;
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

// AVFoundation may change these on another thread, the upcalls go on the main thread
- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change
                       context:(void *)context {
    if (context != OBSERVED) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }
    if (!NSThread.isMainThread) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self changed:keyPath];
        });
        return;
    }
    [self changed:keyPath];
}

- (void)changed:(NSString *)keyPath {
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
            [self fail:_item.error];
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

// The end of the loaded range at the current time, the current time where none holds it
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

// The periodic observer exists only while not at rest, so nothing calls into the image there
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
        __weak MobilefxMediaPlayer *weakSelf = self;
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

// A seek with a completion handler raises before the item is ready, AVPlayer applies the plain one once it is
- (void)seek:(long long)positionMs {
    CMTime time = CMTimeMake(positionMs, 1000);
    if (_item.status != AVPlayerItemStatusReadyToPlay) {
        [_player seekToTime:time toleranceBefore:kCMTimeZero toleranceAfter:kCMTimeZero];
        return;
    }
    __weak MobilefxMediaPlayer *weakSelf = self;
    [_player seekToTime:time toleranceBefore:kCMTimeZero toleranceAfter:kCMTimeZero
            completionHandler:^(BOOL finished) {
        if (finished) {
            dispatch_async(dispatch_get_main_queue(), ^{
                [weakSelf timeSought];
            });
        }
    }];
}

- (void)timeSought {
    void *thread = mobile_platform_thread();
    if (!_closed && thread != NULL) {
        [self sendTime:thread];
    }
}

// Looping keeps the rate at the end, so the seek to zero plays on without a pause in between
- (void)setLooping:(BOOL)looping {
    _looping = looping;
    _player.actionAtItemEnd = looping ? AVPlayerActionAtItemEndNone : AVPlayerActionAtItemEndPause;
}

- (void)ended {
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
- (void)fail:(NSError *)error {
    void *thread = mobile_platform_thread();
    if (_closed || _failed || thread == NULL) {
        return;
    }
    _failed = YES;
    NSString *message = error.localizedDescription ?: @"Playback failed";
    playerUpcalls.error(thread, _handle, errorType(error), mobile_platform_utf8(message));
}

@end

// MediaPlayer in the image calls this from any thread: the id of a new paused player, which prepares on the main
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
        players[@(playerId)] = [[MobilefxMediaPlayer alloc] initWithHandle:handle url:parsed headers:headerFields];
    });
    return playerId;
}

// MediaPlayer.play in the image calls this from any thread at the rate set last. Plays switch the app to the
// Playback category, as the ring switch silences the default one
void mobilefx_media_player_play(int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMediaPlayer *mediaPlayer = playerOf(player);
        if (mediaPlayer == nil) {
            return;
        }
        updatePlaybackCategory(mediaPlayer);
        [mediaPlayer.player play];
    });
}

// MediaPlayer.pause in the image calls this from any thread
void mobilefx_media_player_pause(int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player).player pause];
    });
}

// MediaPlayer.seek in the image calls this from any thread, the position in milliseconds
void mobilefx_media_player_seek(int player, long long positionMs) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player) seek:positionMs];
    });
}

// MediaPlayer's rate in the image calls this from any thread, now when playing, else at the next play. Writing
// AVPlayer.rate at rest would start playback, play takes defaultRate
void mobilefx_media_player_set_rate(int player, double rate) {
    dispatch_async(dispatch_get_main_queue(), ^{
        AVPlayer *avPlayer = playerOf(player).player;
        avPlayer.defaultRate = (float) rate;
        if (avPlayer.rate != 0) {
            avPlayer.rate = (float) rate;
        }
    });
}

// MediaPlayer's volume in the image calls this from any thread, from 0 to 1
void mobilefx_media_player_set_volume(int player, double volume) {
    dispatch_async(dispatch_get_main_queue(), ^{
        playerOf(player).player.volume = (float) volume;
    });
}

// MediaPlayer's looping in the image calls this from any thread
void mobilefx_media_player_set_looping(int player, int looping) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [playerOf(player) setLooping:looping != 0];
    });
}

// MediaPlayer's mixWithOthers in the image calls this from any thread, applied to the session at once while playing
void mobilefx_media_player_set_mix_with_others(int player, int mix) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMediaPlayer *mediaPlayer = playerOf(player);
        mediaPlayer.mixWithOthers = mix != 0;
        if (mediaPlayer.player.rate != 0) {
            updatePlaybackCategory(nil);
        }
    });
}

// MediaPlayer.close in the image calls this from any thread: removes the observers, unbinds and releases the player,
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

// MediaView in the image calls this from any thread: the id of a new view that calls back with handle. Closing the
// handle unbinds its player, which plays on as audio, and ends with the unregister of handle
int mobilefx_media_view_create(void *handle, OnFullscreen fullscreenUpcall, OnUnregister unregisterUpcall) {
    onViewFullscreen = fullscreenUpcall;
    onViewUnregister = unregisterUpcall;
    return mobile_platform_native_view_add(^UIView *{
        MobilefxMediaView *mediaView = [[MobilefxMediaView alloc] initWithFrame:CGRectZero];
        mediaView.handle = handle;
        return mediaView;
    }, ^(UIView *view) {
        MobilefxMediaView *mediaView = (MobilefxMediaView *) view;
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

// MediaView's player in the image calls this from any thread, 0 for none. One view per player, so a player
// another view shows moves here
void mobilefx_media_view_set_player(int view, int player) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMediaView *mediaView = viewOf(view);
        if (mediaView == nil) {
            return;
        }
        playerOf(mediaView.playerId).viewId = 0;
        [mediaView setPlayer:nil playerId:0];
        MobilefxMediaPlayer *mediaPlayer = playerOf(player);
        if (mediaPlayer != nil) {
            [viewOf(mediaPlayer.viewId) setPlayer:nil playerId:0];
            mediaPlayer.viewId = view;
            [mediaView setPlayer:mediaPlayer.player playerId:player];
        }
    });
}

// MediaView's layout in the image calls this from any thread: 0 fits the video of that size into the view's frame,
// 1 crops it to fill the frame, 2 stretches it there, as does a size of 0 by 0 while unknown. The layer only needs
// the mode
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

// MediaView's controls in the image calls this from any thread: the platform's player controls with fullscreen,
// picture in picture, AirPlay and the caption menu, off by default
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

// MediaView's enterFullscreen and exitFullscreen in the image call this from the FX thread: 1 enters, 0 leaves
void mobilefx_media_view_set_fullscreen(int view, int fullscreen) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [viewOf(view) setFullscreen:fullscreen != 0];
    });
}
