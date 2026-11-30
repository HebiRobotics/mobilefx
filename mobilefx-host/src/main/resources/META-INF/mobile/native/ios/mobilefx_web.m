// iOS natives of WebView, linked into the image: a WKWebView per view, whose delegate calls back into
// the image on the main thread.

#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>
#include "mobile_platform.h"

// Entry points of the image, which mobilefx_web_create hands over
typedef void (*OnLoadStarted)(void *thread, void *handle, const char *url);
typedef void (*OnProgress)(void *thread, void *handle, double progress);
typedef void (*OnLoadFinished)(void *thread, void *handle, const char *url);
typedef void (*OnLoadFailed)(void *thread, void *handle, int cancelled, const char *url, const char *message,
        int domain, int code);
typedef void (*OnTitle)(void *thread, void *handle, const char *title);
typedef void (*OnLocation)(void *thread, void *handle, const char *url);
typedef void (*OnScriptResult)(void *thread, void *handle, long long call, const char *json, const char *error);
typedef void (*OnFunctionCall)(void *thread, void *handle, long long call, const char *message);
typedef void (*OnBackForward)(void *thread, void *handle, int canGoBack, int canGoForward);
typedef void (*OnDialog)(void *thread, void *handle, long long call, int kind, const char *message,
        const char *defaultValue);
typedef void (*OnNavigation)(void *thread, void *handle, long long call, const char *url, int userGesture);
typedef void (*OnPermission)(void *thread, void *handle, long long call, const char *origin, int kinds);
typedef void (*OnHttpAuth)(void *thread, void *handle, long long call, const char *host, const char *realm);
typedef void (*OnHttpError)(void *thread, void *handle, const char *url, int status);
typedef void (*OnProcessGone)(void *thread, void *handle);
typedef void (*OnDownload)(void *thread, void *handle, const char *url, const char *mimeType,
        const char *suggestedName, long long contentLength);
typedef void (*OnConsole)(void *thread, void *handle, int level, const char *message);
typedef void (*OnScroll)(void *thread, void *handle, double x, double y);
typedef void (*OnAsset)(void *thread, void *handle, const char *path, void *request);
typedef void (*OnUnregister)(void *thread, void *handle);

// The table of mobilefx_web_create, in the order of the upcalls in WebEngine.java and of WebEngineUpcalls.create
typedef struct {
    OnLoadStarted loadStarted;
    OnProgress progress;
    OnLoadFinished loadFinished;
    OnLoadFailed loadFailed;
    OnTitle title;
    OnLocation location;
    OnScriptResult scriptResult;
    OnFunctionCall functionCall;
    OnBackForward backForward;
    OnDialog dialog;
    OnNavigation navigation;
    OnPermission permission;
    OnHttpAuth httpAuth;
    OnHttpError httpError;
    OnProcessGone processGone;
    OnDownload download;
    OnConsole console;
    OnScroll scroll;
    OnAsset asset;
    OnUnregister unregister;
} EngineUpcalls;

// Code addresses in the image, valid for the process, so keeping them past the return is no pointer the caller owns.
// Every upcall comes from a view that a create made, so none runs before the first create sets them
static EngineUpcalls engine;

// Entry points of the image, which the WebData natives hand over, apart from the engine's as WebData needs no web view
typedef void (*OnCookies)(void *thread, long long call, const char *json);
typedef void (*OnDataDone)(void *thread, long long call, int ok);

// Code addresses in the image like the engine's, set before each WebData native starts its work
static OnCookies onCookies;
static OnDataDone onDataDone;

// The name of the function channel's message handler
static NSString *const FUNCTIONS = @"__mobilefx";

// The name of the console's message handler, and the document start script that wraps console.log, debug, info,
// warn and error, once per page, to post their level 0 to 4 and message to it while it is there, and posts uncaught
// errors and rejections as errors in Chromium's words
static NSString *const CONSOLE = @"__mobilefxConsole";
static NSString *const CONSOLE_SCRIPT = @"(function(){if(window.__mobilefxConsole)return;window.__mobilefxConsole=true;"
        "function post(level,message){try{var handler=window.webkit.messageHandlers.__mobilefxConsole;if(handler)"
        "handler.postMessage({level:level,message:message})}catch(e){}}"
        "['log','debug','info','warn','error'].forEach(function(name,level){var original=console[name];"
        "console[name]=function(){post(level,Array.prototype.map.call(arguments,String).join(' '));"
        "return original.apply(console,arguments)}});"
        "window.addEventListener('error',function(e){post(4,'Uncaught '+(e.error!=null?String(e.error):e.message))});"
        "window.addEventListener('unhandledrejection',function(e){post(4,'Uncaught (in promise) '+String(e.reason))})})()";

// The KVO context of the delegates
static void *const OBSERVED = (void *) &OBSERVED;

// The KVO context of the scroll views while the image hears their scrolls
static void *const SCROLLED = (void *) &SCROLLED;

// The web view properties each delegate observes
static NSArray<NSString *> *observedKeys(void) {
    return @[@"title", @"URL", @"estimatedProgress", @"canGoBack", @"canGoForward"];
}

// The scroll view properties observed while the image hears the page's scrolls: the offset and the zoom it is
// divided by, as a zoom can leave the offset alone
static NSArray<NSString *> *scrollKeys(void) {
    return @[@"contentOffset", @"zoomScale"];
}

// A string of UIKit's own table, the key itself where it has none
static NSString *uikitString(NSString *key) {
    return [[NSBundle bundleForClass:UIApplication.class] localizedStringForKey:key value:key table:nil];
}

// The web view's URL, "" for none
static const char *urlString(WKWebView *webView) {
    return mobile_platform_utf8(webView.URL.absoluteString);
}

// Main thread only: the navigation and UI delegate and observer of one view, which the web view holds weakly,
// and the handler of its functions and console, which the content controller holds until detach removes them
@interface MobilefxWebDelegate : NSObject <WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandlerWithReply,
        WKScriptMessageHandler>
@property (nonatomic, readonly) void *handle;
@property (nonatomic, readonly) WKWebView *webView;
@property (nonatomic) BOOL javaScriptEnabled;
@property (nonatomic) int dialogHandlers;
@property (nonatomic) BOOL navigationHandler;
@property (nonatomic) BOOL permissionHandler;
@property (nonatomic) BOOL httpAuthHandler;
@property (nonatomic) BOOL ownLoad;
@property (nonatomic) WKNavigation *latest;
@property (nonatomic) double fontScale;
@property (nonatomic) BOOL autoplay;
@property (nonatomic) BOOL assets;
- (void)setFunctions:(NSString *)script;
- (void)setConsoleHandler:(BOOL)on;
- (void)setScrollHandler:(BOOL)on;
- (void)answer:(long long)call reply:(NSString *)reply;
- (void)answerDialog:(long long)call ok:(BOOL)ok text:(NSString *)text;
- (void)answerNavigation:(long long)call allow:(BOOL)allow;
- (void)loadOwnWith:(WKNavigation *(^)(WKWebView *))load;
- (void)answerPermission:(long long)call granted:(BOOL)granted;
- (void)answerHttpAuth:(long long)call user:(NSString *)user password:(NSString *)password;
@end

// Main thread only, by view id
static NSMutableDictionary<NSNumber *, MobilefxWebDelegate *> *delegates;

// The delegate of an id, nil for none and once closed
static MobilefxWebDelegate *delegateOf(int viewId) {
    return delegates[@(viewId)];
}

// The image thread for an upcall of a delegate, NULL without one and once it is detached
static void *threadOf(MobilefxWebDelegate *delegate) {
    return delegate.handle == NULL ? NULL : mobile_platform_thread();
}

// Main thread only: whether Safari's Web Inspector may attach to every view
static BOOL inspectable;

// WebKit has the switch per view and from iOS 16.4
static void applyInspectable(WKWebView *webView) {
    if (@available(iOS 16.4, *)) {
        webView.inspectable = inspectable;
    }
}

// Main thread only: the files of the asset origin app://localhost for one view, which the image answers inside each
// request. The web view's configuration holds the handler, so it holds its delegate weakly
@interface MobilefxWebAssets : NSObject <WKURLSchemeHandler>
@property (nonatomic, weak) MobilefxWebDelegate *delegate;
@end

// The image's reply to one request of the assets, nil without a file
@interface MobilefxWebAssetReply : NSObject
@property (nonatomic) NSData *body;
@property (nonatomic) NSString *mimeType;
@end

@implementation MobilefxWebAssetReply
@end

@implementation MobilefxWebAssets

// The whole file, else a 404, as a response with the text in UTF-8
- (void)webView:(WKWebView *)webView startURLSchemeTask:(id<WKURLSchemeTask>)task {
    MobilefxWebDelegate *delegate = _delegate;
    void *thread = threadOf(delegate);
    NSURL *url = task.request.URL;
    MobilefxWebAssetReply *reply = [[MobilefxWebAssetReply alloc] init];
    if (thread != NULL) {
        engine.asset(thread, delegate.handle, mobile_platform_utf8(url.path), (__bridge void *) reply);
    }
    BOOL found = reply.body != nil;
    NSData *body = found ? reply.body : [NSData data];
    NSString *type = found ? reply.mimeType : @"text/plain";
    NSDictionary<NSString *, NSString *> *headers = @{
            @"Content-Type": [type stringByAppendingString:@"; charset=utf-8"],
            @"Content-Length": [NSString stringWithFormat:@"%lu", (unsigned long) body.length]};
    NSHTTPURLResponse *response = [[NSHTTPURLResponse alloc] initWithURL:url statusCode:found ? 200 : 404
            HTTPVersion:@"HTTP/1.1" headerFields:headers];
    [task didReceiveResponse:response];
    if (body.length > 0) {
        [task didReceiveData:body];
    }
    [task didFinish];
}

// Every request is answered inside its start
- (void)webView:(WKWebView *)webView stopURLSchemeTask:(id<WKURLSchemeTask>)task {
}

@end

// The image's reply inside the asset upcall, copied before it returns. Called directly by the image
void mobilefx_web_asset_reply(void *request, const char *mimeType, const char *bytes, int length) {
    MobilefxWebAssetReply *reply = (__bridge MobilefxWebAssetReply *) request;
    reply.body = [NSData dataWithBytes:bytes length:(NSUInteger) length];
    reply.mimeType = mobile_platform_copy_string(mimeType);
}

// A new web view's configuration, whose media waits for a tap unless autoplay, with the assets' handler if any
static WKWebViewConfiguration *newConfiguration(BOOL autoplay, MobilefxWebAssets *assets) {
    WKWebViewConfiguration *configuration = [[WKWebViewConfiguration alloc] init];
    // Videos play in the page instead of fullscreen, as in Safari
    configuration.allowsInlineMediaPlayback = YES;
    configuration.mediaTypesRequiringUserActionForPlayback = autoplay ? WKAudiovisualMediaTypeNone
            : WKAudiovisualMediaTypeAll;
    if (assets != nil) {
        // WebKit refuses a handler for the schemes it handles itself, such as https
        [configuration setURLSchemeHandler:assets forURLScheme:@"app"];
    }
    return configuration;
}

@implementation MobilefxWebDelegate {
    WKUserScript *_functions;
    // the app's last load, made again in a new view until the page navigates elsewhere
    WKNavigation *(^_ownReplay)(WKWebView *);
    BOOL _ownCurrent;
    WKUserScript *_textSize;
    WKUserScript *_console;
    BOOL _scrollHandler;
    long long _lastCall;
    NSMutableDictionary<NSNumber *, void (^)(id, NSString *)> *_calls;
    NSMutableDictionary<NSNumber *, void (^)(BOOL, NSString *)> *_dialogs;
    UIAlertController *_dialog;
    void (^_dialogAnswer)(BOOL, NSString *);
    NSMutableDictionary<NSNumber *, void (^)(BOOL)> *_navigations;
    NSMutableDictionary<NSNumber *, void (^)(WKPermissionDecision)> *_permissions;
    NSMutableDictionary<NSNumber *, void (^)(NSURLSessionAuthChallengeDisposition, NSURLCredential *)> *_httpAuths;
}

- (instancetype)initWithHandle:(void *)handle webView:(WKWebView *)webView {
    if ((self = [super init])) {
        _handle = handle;
        _javaScriptEnabled = YES;
        _fontScale = 1.0;
        _calls = [NSMutableDictionary dictionary];
        _dialogs = [NSMutableDictionary dictionary];
        _navigations = [NSMutableDictionary dictionary];
        _permissions = [NSMutableDictionary dictionary];
        _httpAuths = [NSMutableDictionary dictionary];
        [self attach:webView];
    }
    return self;
}

- (void)attach:(WKWebView *)webView {
    _webView = webView;
    for (NSString *key in observedKeys()) {
        [webView addObserver:self forKeyPath:key options:NSKeyValueObservingOptionNew context:OBSERVED];
    }
    if (_scrollHandler) {
        [self observeScroll:webView.scrollView];
    }
    webView.navigationDelegate = self;
    webView.UIDelegate = self;
}

- (void)detach {
    _handle = NULL;
    [self setScrollHandler:NO];
    [self leave];
    [self setFunctions:nil];
    [self setConsoleHandler:NO];
}

// Detach and an autoplay or assets change call this on the main thread: the web view is let go with its open calls
- (void)leave {
    for (NSString *key in observedKeys()) {
        [_webView removeObserver:self forKeyPath:key context:OBSERVED];
    }
    if (_scrollHandler) {
        [self unobserveScroll:_webView.scrollView];
    }
    _webView.navigationDelegate = nil;
    _webView.UIDelegate = nil;
    [_webView stopLoading];
    for (void (^reply)(id, NSString *) in _calls.allValues) {
        reply(nil, @"closed");
    }
    [_calls removeAllObjects];
    [self cancelOpen];
}

- (void)setAutoplay:(BOOL)autoplay {
    if (_autoplay == autoplay) {
        return;
    }
    _autoplay = autoplay;
    [self replaceWebView];
}

- (void)setAssets:(BOOL)assets {
    if (_assets == assets) {
        return;
    }
    _assets = assets;
    [self replaceWebView];
}

// WebKit reads the media setting and the scheme handlers at creation only, so a change swaps in a new web view with
// this one's scripts, user agent and background and loads the current page in it, with a new history: the app's own
// last load as it was made until the page navigated elsewhere, else the URL
- (void)replaceWebView {
    WKWebView *old = _webView;
    NSURL *url = old.URL;
    BOOL own = _ownReplay != nil && _ownCurrent;
    [self leave];
    MobilefxWebAssets *assets = nil;
    if (_assets) {
        assets = [[MobilefxWebAssets alloc] init];
        assets.delegate = self;
    }
    WKWebViewConfiguration *configuration = newConfiguration(_autoplay, assets);
    configuration.userContentController = old.configuration.userContentController;
    WKWebView *webView = [[WKWebView alloc] initWithFrame:old.frame configuration:configuration];
    webView.autoresizingMask = old.autoresizingMask;
    webView.customUserAgent = old.customUserAgent;
    // only a set background makes the view not opaque
    if (!old.opaque) {
        webView.opaque = NO;
        webView.backgroundColor = old.backgroundColor;
        webView.scrollView.backgroundColor = old.scrollView.backgroundColor;
        webView.underPageBackgroundColor = old.underPageBackgroundColor;
    }
    applyInspectable(webView);
    [old.superview insertSubview:webView aboveSubview:old];
    [old removeFromSuperview];
    [self attach:webView];
    void *thread = threadOf(self);
    if (thread != NULL) {
        // the new view starts empty, whatever it loads next tells its own title and offset
        engine.backForward(thread, _handle, NO, NO);
        engine.title(thread, _handle, "");
        if (_scrollHandler) {
            engine.scroll(thread, _handle, 0, 0);
        }
    }
    if (own) {
        [self loadOwnWith:_ownReplay];
    } else if (url != nil) {
        [self loadOwn:[NSURLRequest requestWithURL:url]];
    }
}

// Detach and the terminated content process call this on the main thread
- (void)cancelOpen {
    // WebKit raises when a dialog's completion handler goes uncalled
    if (_dialog != nil) {
        [_dialog dismissViewControllerAnimated:NO completion:nil];
        [self closeDialog:NO];
    }
    for (void (^answer)(BOOL, NSString *) in _dialogs.allValues) {
        answer(NO, nil);
    }
    [_dialogs removeAllObjects];
    // and when a navigation's decision handler goes uncalled
    for (void (^decide)(BOOL) in _navigations.allValues) {
        decide(NO);
    }
    [_navigations removeAllObjects];
    for (void (^decide)(WKPermissionDecision) in _permissions.allValues) {
        decide(WKPermissionDecisionDeny);
    }
    [_permissions removeAllObjects];
    for (void (^answer)(NSURLSessionAuthChallengeDisposition, NSURLCredential *) in _httpAuths.allValues) {
        answer(NSURLSessionAuthChallengeCancelAuthenticationChallenge, nil);
    }
    [_httpAuths removeAllObjects];
}

// A document start script of the main frame in the page world
static WKUserScript *startScript(NSString *source) {
    return [[WKUserScript alloc] initWithSource:source injectionTime:WKUserScriptInjectionTimeAtDocumentStart
            forMainFrameOnly:YES inContentWorld:WKContentWorld.pageWorld];
}

// WebKit has no single script removal, so the functions, the text size and the console are added again together
- (void)updateUserScripts {
    WKUserContentController *controller = _webView.configuration.userContentController;
    [controller removeAllUserScripts];
    if (_functions != nil) {
        [controller addUserScript:_functions];
    }
    if (_textSize != nil) {
        [controller addUserScript:_textSize];
    }
    if (_console != nil) {
        [controller addUserScript:_console];
    }
}

// WebKit has no console API, so the console script wraps it in the current page and the ones loaded afterwards
- (void)setConsoleHandler:(BOOL)on {
    if ((_console != nil) == on) {
        return;
    }
    WKUserContentController *controller = _webView.configuration.userContentController;
    if (on) {
        [controller addScriptMessageHandler:self contentWorld:WKContentWorld.pageWorld name:CONSOLE];
        [_webView evaluateJavaScript:CONSOLE_SCRIPT completionHandler:nil];
    } else {
        [controller removeScriptMessageHandlerForName:CONSOLE contentWorld:WKContentWorld.pageWorld];
    }
    _console = on ? startScript(CONSOLE_SCRIPT) : nil;
    [self updateUserScripts];
}

// The scroll view's delegate is WebKit's, so its offset is observed instead, only while on
- (void)setScrollHandler:(BOOL)on {
    if (_scrollHandler == on) {
        return;
    }
    _scrollHandler = on;
    if (on) {
        [self observeScroll:_webView.scrollView];
    } else {
        [self unobserveScroll:_webView.scrollView];
    }
}

- (void)observeScroll:(UIScrollView *)scrollView {
    for (NSString *key in scrollKeys()) {
        [scrollView addObserver:self forKeyPath:key options:NSKeyValueObservingOptionNew context:SCROLLED];
    }
}

- (void)unobserveScroll:(UIScrollView *)scrollView {
    for (NSString *key in scrollKeys()) {
        [scrollView removeObserver:self forKeyPath:key context:SCROLLED];
    }
}

- (void)userContentController:(WKUserContentController *)controller didReceiveScriptMessage:(WKScriptMessage *)message {
    NSDictionary *body = message.body;
    if (![body isKindOfClass:NSDictionary.class] || ![body[@"level"] isKindOfClass:NSNumber.class]
            || ![body[@"message"] isKindOfClass:NSString.class]) {
        return;
    }
    void *thread = threadOf(self);
    if (thread != NULL) {
        engine.console(thread, _handle, [body[@"level"] intValue], mobile_platform_utf8(body[@"message"]));
    }
}

- (void)setFunctions:(NSString *)script {
    WKUserContentController *controller = _webView.configuration.userContentController;
    if (_functions != nil) {
        if (script == nil) {
            [controller removeScriptMessageHandlerForName:FUNCTIONS contentWorld:WKContentWorld.pageWorld];
        }
    } else if (script != nil) {
        [controller addScriptMessageHandlerWithReply:self contentWorld:WKContentWorld.pageWorld name:FUNCTIONS];
    }
    _functions = script == nil ? nil : startScript(script);
    [self updateUserScripts];
}

// WebKit has no text zoom, so the root's text size adjust stands in, and 1.0 leaves the page alone
- (void)setFontScale:(double)scale {
    _fontScale = scale;
    NSString *style = scale == 1.0
            ? @"document.documentElement.style.removeProperty('-webkit-text-size-adjust')"
            : [NSString stringWithFormat:@"document.documentElement.style.setProperty('-webkit-text-size-adjust', "
                    "'%g%%', 'important')", scale * 100];
    _textSize = scale == 1.0 ? nil : startScript(style);
    [self updateUserScripts];
    [_webView evaluateJavaScript:style completionHandler:nil];
}

- (void)answer:(long long)call reply:(NSString *)reply {
    void (^handler)(id, NSString *) = _calls[@(call)];
    if (handler != nil) {
        [_calls removeObjectForKey:@(call)];
        handler(reply, nil);
    }
}

- (void)userContentController:(WKUserContentController *)controller didReceiveScriptMessage:(WKScriptMessage *)message
                 replyHandler:(void (^)(id, NSString *))replyHandler {
    if (!message.frameInfo.isMainFrame) {
        replyHandler(nil, @"main frame only");
        return;
    }
    if (![message.body isKindOfClass:NSString.class]) {
        replyHandler(nil, @"bad message");
        return;
    }
    void *thread = threadOf(self);
    if (thread == NULL) {
        replyHandler(nil, @"no image thread");
        return;
    }
    long long call = ++_lastCall;
    _calls[@(call)] = replyHandler;
    engine.functionCall(thread, _handle, call, mobile_platform_utf8((NSString *) message.body));
}

- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change
                       context:(void *)context {
    if (context == SCROLLED) {
        void *thread = threadOf(self);
        if (thread != NULL) {
            // the page's top is at -adjustedContentInset.top, under the bars
            UIScrollView *scrollView = _webView.scrollView;
            CGFloat zoom = scrollView.zoomScale;
            engine.scroll(thread, _handle, scrollView.contentOffset.x / zoom,
                    (scrollView.contentOffset.y + scrollView.adjustedContentInset.top) / zoom);
        }
        return;
    }
    if (context != OBSERVED) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }
    void *thread = threadOf(self);
    if (thread == NULL) {
        return;
    }
    if ([keyPath isEqualToString:@"title"]) {
        engine.title(thread, _handle, mobile_platform_utf8(_webView.title));
    } else if ([keyPath isEqualToString:@"URL"]) {
        engine.location(thread, _handle, urlString(_webView));
    } else if ([keyPath isEqualToString:@"estimatedProgress"]) {
        engine.progress(thread, _handle, _webView.estimatedProgress);
    } else {
        engine.backForward(thread, _handle, _webView.canGoBack, _webView.canGoForward);
    }
}

// The configuration is copied at creation, so JavaScript is set per navigation and changes with the next one
- (void)webView:(WKWebView *)webView decidePolicyForNavigationAction:(WKNavigationAction *)navigationAction
                                                          preferences:(WKWebpagePreferences *)preferences
                                                      decisionHandler:(void (^)(WKNavigationActionPolicy, WKWebpagePreferences *))decisionHandler {
    preferences.allowsContentJavaScript = _javaScriptEnabled;
    WKFrameInfo *target = navigationAction.targetFrame;
    // A link with the download attribute is a download event, not a page, as on Android
    if (navigationAction.shouldPerformDownload && (target == nil || target.isMainFrame)) {
        decisionHandler(WKNavigationActionPolicyCancel, preferences);
        void *thread = threadOf(self);
        if (thread != NULL) {
            engine.download(thread, _handle, mobile_platform_utf8(navigationAction.request.URL.absoluteString),
                    "", "", -1);
        }
        return;
    }
    NSURLRequest *request = navigationAction.request;
    BOOL ownLoad = _ownLoad && target.isMainFrame;
    if (target.isMainFrame) {
        _ownLoad = NO;
    }
    // window.open and target=_blank load in this view, as no other view exists for them
    __weak MobilefxWebDelegate *weakSelf = self;
    void (^decide)(BOOL) = ^(BOOL allow) {
        if (target == nil) {
            decisionHandler(WKNavigationActionPolicyCancel, preferences);
            if (allow) {
                [weakSelf loadOwn:request];
            }
        } else {
            decisionHandler(allow ? WKNavigationActionPolicyAllow : WKNavigationActionPolicyCancel, preferences);
            MobilefxWebDelegate *strongSelf = weakSelf;
            if (allow && !ownLoad && target.isMainFrame && strongSelf != nil) {
                strongSelf->_ownCurrent = NO;
            }
        }
    };
    WKNavigationType type = navigationAction.navigationType;
    BOOL ask = _navigationHandler && !ownLoad && (target == nil || target.isMainFrame)
            && type != WKNavigationTypeReload && type != WKNavigationTypeBackForward
            && [request.HTTPMethod isEqualToString:@"GET"];
    void *thread = ask ? threadOf(self) : NULL;
    if (thread == NULL) {
        decide(YES);
        return;
    }
    long long call = ++_lastCall;
    _navigations[@(call)] = decide;
    engine.navigation(thread, _handle, call, mobile_platform_utf8(request.URL.absoluteString),
            type == WKNavigationTypeLinkActivated || type == WKNavigationTypeFormSubmitted);
}

// The policy decision and the loads of the image call this on the main thread: a load the navigation
// handler is not asked about
- (void)loadOwn:(NSURLRequest *)request {
    NSURLRequest *copy = [request copy];
    [self loadOwnWith:^WKNavigation *(WKWebView *webView) {
        return [webView loadRequest:copy];
    }];
}

- (void)loadOwnWith:(WKNavigation *(^)(WKWebView *))load {
    _ownLoad = YES;
    _ownReplay = [load copy];
    _ownCurrent = YES;
    _latest = _ownReplay(_webView);
}

- (void)answerNavigation:(long long)call allow:(BOOL)allow {
    void (^decide)(BOOL) = _navigations[@(call)];
    if (decide != nil) {
        [_navigations removeObjectForKey:@(call)];
        decide(allow);
    }
}

- (void)webView:(WKWebView *)webView didStartProvisionalNavigation:(WKNavigation *)navigation {
    _latest = navigation;
    void *thread = threadOf(self);
    if (thread != NULL) {
        engine.loadStarted(thread, _handle, urlString(webView));
    }
}

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    void *thread = threadOf(self);
    if (thread != NULL) {
        engine.loadFinished(thread, _handle, urlString(webView));
    }
}

- (void)failed:(WKNavigation *)navigation error:(NSError *)error {
    void *thread = threadOf(self);
    if (thread != NULL) {
        // a navigation the policy cancelled fails as frame load interrupted
        BOOL cancelled = ([error.domain isEqualToString:NSURLErrorDomain] && error.code == NSURLErrorCancelled)
                || ([error.domain isEqualToString:@"WebKitErrorDomain"] && error.code == 102);
        // a load replaced by a newer one is cancelled too, and the newer one keeps loading
        if (cancelled && navigation != _latest) {
            return;
        }
        // the domain 2 for NSURLErrorDomain, 3 for any other
        int domain = [error.domain isEqualToString:NSURLErrorDomain] ? 2 : 3;
        // a provisional failure leaves the view on the previous page, the error names the url that failed
        id failing = error.userInfo[NSURLErrorFailingURLErrorKey];
        const char *url = [failing isKindOfClass:NSURL.class] ? mobile_platform_utf8(((NSURL *) failing).absoluteString)
                : urlString(_webView);
        engine.loadFailed(thread, _handle, cancelled, url,
                mobile_platform_utf8(error.localizedDescription), domain, (int) error.code);
    }
}

- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    [self failed:navigation error:error];
}

- (void)webView:(WKWebView *)webView didFailNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    [self failed:navigation error:error];
}

// The navigation delegate calls this on the main thread once the response of a navigation arrived
- (void)webView:(WKWebView *)webView decidePolicyForNavigationResponse:(WKNavigationResponse *)navigationResponse
                                                       decisionHandler:(void (^)(WKNavigationResponsePolicy))decisionHandler {
    NSURLResponse *response = navigationResponse.response;
    NSInteger status = [response isKindOfClass:[NSHTTPURLResponse class]] ? ((NSHTTPURLResponse *) response).statusCode : 0;
    if (navigationResponse.isForMainFrame && status >= 400) {
        void *thread = threadOf(self);
        if (thread != NULL) {
            engine.httpError(thread, _handle, mobile_platform_utf8(response.URL.absoluteString),
                    (int) status);
        }
    }
    // An error without a body to show, as a 401 with none, is the server's page and not a download
    BOOL download = !navigationResponse.canShowMIMEType && status < 400;
    if (navigationResponse.isForMainFrame && download) {
        void *thread = threadOf(self);
        if (thread != NULL) {
            engine.download(thread, _handle, mobile_platform_utf8(response.URL.absoluteString),
                    mobile_platform_utf8(response.MIMEType), mobile_platform_utf8(response.suggestedFilename),
                    response.expectedContentLength);
        }
    }
    decisionHandler(download ? WKNavigationResponsePolicyCancel : WKNavigationResponsePolicyAllow);
}

// The navigation delegate calls this on the main thread: the page is gone with the open calls of its dialogs,
// navigations and permissions
- (void)webViewWebContentProcessDidTerminate:(WKWebView *)webView {
    [self cancelOpen];
    void *thread = threadOf(self);
    if (thread != NULL) {
        engine.processGone(thread, _handle);
    }
}

// The UI delegate calls this on the main thread: a call of the image when it handles dialogs, else UIKit's dialog
- (void)dialog:(int)kind message:(NSString *)message defaultText:(NSString *)defaultText frame:(WKFrameInfo *)frame
        answer:(void (^)(BOOL, NSString *))answer {
    if (_dialogHandlers == 0) {
        [self showDialog:kind message:message defaultText:defaultText frame:frame answer:answer];
        return;
    }
    void *thread = threadOf(self);
    if (thread == NULL) {
        answer(NO, nil);
        return;
    }
    long long call = ++_lastCall;
    _dialogs[@(call)] = answer;
    engine.dialog(thread, _handle, call, kind, mobile_platform_utf8(message),
            kind == 2 ? mobile_platform_utf8(defaultText) : NULL);
}

// The platform's dialog, presented from the topmost controller of the view's window, cancelled without one
- (void)showDialog:(int)kind message:(NSString *)message defaultText:(NSString *)defaultText frame:(WKFrameInfo *)frame
            answer:(void (^)(BOOL, NSString *))answer {
    UIViewController *presenter = _webView.window.rootViewController;
    while (presenter.presentedViewController != nil) {
        presenter = presenter.presentedViewController;
    }
    if (presenter == nil || _dialog != nil) {
        answer(NO, nil);
        return;
    }
    NSString *host = frame.securityOrigin.host;
    UIAlertController *alert = [UIAlertController alertControllerWithTitle:host.length == 0 ? nil : host
            message:message preferredStyle:UIAlertControllerStyleAlert];
    __weak MobilefxWebDelegate *weakSelf = self;
    if (kind == 2) {
        [alert addTextFieldWithConfigurationHandler:^(UITextField *field) {
            field.text = defaultText;
        }];
    }
    if (kind != 0) {
        [alert addAction:[UIAlertAction actionWithTitle:uikitString(@"Cancel") style:UIAlertActionStyleCancel
                handler:^(UIAlertAction *action) {
            [weakSelf closeDialog:NO];
        }]];
    }
    [alert addAction:[UIAlertAction actionWithTitle:uikitString(@"OK") style:UIAlertActionStyleDefault
            handler:^(UIAlertAction *action) {
        [weakSelf closeDialog:YES];
    }]];
    _dialog = alert;
    _dialogAnswer = answer;
    [presenter presentViewController:alert animated:YES completion:nil];
}

// The platform's dialog's actions and cancelOpen call this on the main thread, once the dialog is gone
- (void)closeDialog:(BOOL)ok {
    void (^answer)(BOOL, NSString *) = _dialogAnswer;
    NSString *text = ok ? _dialog.textFields.firstObject.text : nil;
    _dialog = nil;
    _dialogAnswer = nil;
    if (answer != nil) {
        answer(ok, text);
    }
}

- (void)answerDialog:(long long)call ok:(BOOL)ok text:(NSString *)text {
    void (^answer)(BOOL, NSString *) = _dialogs[@(call)];
    if (answer != nil) {
        [_dialogs removeObjectForKey:@(call)];
        answer(ok, text);
    }
}

- (void)webView:(WKWebView *)webView runJavaScriptAlertPanelWithMessage:(NSString *)message
        initiatedByFrame:(WKFrameInfo *)frame completionHandler:(void (^)(void))completionHandler {
    [self dialog:0 message:message defaultText:nil frame:frame answer:^(BOOL ok, NSString *text) {
        completionHandler();
    }];
}

- (void)webView:(WKWebView *)webView runJavaScriptConfirmPanelWithMessage:(NSString *)message
        initiatedByFrame:(WKFrameInfo *)frame completionHandler:(void (^)(BOOL))completionHandler {
    [self dialog:1 message:message defaultText:nil frame:frame answer:^(BOOL ok, NSString *text) {
        completionHandler(ok);
    }];
}

- (void)webView:(WKWebView *)webView runJavaScriptTextInputPanelWithPrompt:(NSString *)prompt
        defaultText:(NSString *)defaultText initiatedByFrame:(WKFrameInfo *)frame
        completionHandler:(void (^)(NSString *))completionHandler {
    [self dialog:2 message:prompt defaultText:defaultText frame:frame answer:^(BOOL ok, NSString *text) {
        completionHandler(ok ? text : nil);
    }];
}

// The UI delegate calls this on the main thread: a call of the image when it handles permissions, else WebKit's
// own question
- (void)webView:(WKWebView *)webView requestMediaCapturePermissionForOrigin:(WKSecurityOrigin *)origin
        initiatedByFrame:(WKFrameInfo *)frame type:(WKMediaCaptureType)type
        decisionHandler:(void (^)(WKPermissionDecision))decisionHandler {
    // iOS ends the app when a capture starts without the Info.plist's reason, so a page cannot ask then
    NSDictionary *info = NSBundle.mainBundle.infoDictionary;
    if ((type != WKMediaCaptureTypeMicrophone && info[@"NSCameraUsageDescription"] == nil)
            || (type != WKMediaCaptureTypeCamera && info[@"NSMicrophoneUsageDescription"] == nil)) {
        decisionHandler(WKPermissionDecisionDeny);
        return;
    }
    if (!_permissionHandler) {
        decisionHandler(WKPermissionDecisionPrompt);
        return;
    }
    void *thread = threadOf(self);
    if (thread == NULL) {
        decisionHandler(WKPermissionDecisionDeny);
        return;
    }
    int kinds = type == WKMediaCaptureTypeCamera ? 1 : type == WKMediaCaptureTypeMicrophone ? 2 : 3;
    NSString *name = origin.port == 0 ? [NSString stringWithFormat:@"%@://%@", origin.protocol, origin.host]
            : [NSString stringWithFormat:@"%@://%@:%ld", origin.protocol, origin.host, (long) origin.port];
    long long call = ++_lastCall;
    _permissions[@(call)] = decisionHandler;
    engine.permission(thread, _handle, call, mobile_platform_utf8(name), kinds);
}

- (void)answerPermission:(long long)call granted:(BOOL)granted {
    void (^decide)(WKPermissionDecision) = _permissions[@(call)];
    if (decide != nil) {
        [_permissions removeObjectForKey:@(call)];
        decide(granted ? WKPermissionDecisionGrant : WKPermissionDecisionDeny);
    }
}

// The navigation delegate calls this on the main thread: a call of the image for a login when it handles them,
// else a remembered login on the first try or the server's page for it without one, and WebKit's default
// handling for server trust and client certificates
- (void)webView:(WKWebView *)webView didReceiveAuthenticationChallenge:(NSURLAuthenticationChallenge *)challenge
        completionHandler:(void (^)(NSURLSessionAuthChallengeDisposition, NSURLCredential *))completionHandler {
    NSURLProtectionSpace *space = challenge.protectionSpace;
    NSString *method = space.authenticationMethod;
    BOOL login = [method isEqualToString:NSURLAuthenticationMethodHTTPBasic]
            || [method isEqualToString:NSURLAuthenticationMethodHTTPDigest]
            || [method isEqualToString:NSURLAuthenticationMethodNTLM];
    if (!login) {
        completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, nil);
        return;
    }
    void *thread = _httpAuthHandler ? threadOf(self) : NULL;
    if (thread == NULL) {
        // A nil credential continues without one, so the 401 response loads
        NSURLCredential *proposed = challenge.proposedCredential;
        BOOL remembered = proposed.hasPassword && challenge.previousFailureCount == 0;
        completionHandler(NSURLSessionAuthChallengeUseCredential, remembered ? proposed : nil);
        return;
    }
    long long call = ++_lastCall;
    _httpAuths[@(call)] = completionHandler;
    engine.httpAuth(thread, _handle, call, mobile_platform_utf8(space.host),
            mobile_platform_utf8(space.realm));
}

- (void)answerHttpAuth:(long long)call user:(NSString *)user password:(NSString *)password {
    void (^answer)(NSURLSessionAuthChallengeDisposition, NSURLCredential *) = _httpAuths[@(call)];
    if (answer == nil) {
        return;
    }
    [_httpAuths removeObjectForKey:@(call)];
    if (user == nil) {
        answer(NSURLSessionAuthChallengeUseCredential, nil);
    } else {
        answer(NSURLSessionAuthChallengeUseCredential, [NSURLCredential credentialWithUser:user password:password
                persistence:NSURLCredentialPersistenceForSession]);
    }
}

@end

// WebEngine.create0 in the image calls this from any thread: the id of a new web view, whose delegate
// attaches on the main queue after the add's block and calls back with handle. Closing the view detaches the
// observers and the delegate before the view goes and ends with the unregister of handle
int mobilefx_web_create(void *handle, const EngineUpcalls *upcalls) {
    engine = *upcalls;
    __block int viewId = 0;
    viewId = mobile_platform_native_view_add(^UIView *{
        // The web view fills a plain view, so an autoplay or assets change can swap it
        UIView *container = [[UIView alloc] initWithFrame:CGRectZero];
        WKWebView *webView = [[WKWebView alloc] initWithFrame:container.bounds configuration:newConfiguration(NO,
                nil)];
        webView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
        [container addSubview:webView];
        return container;
    }, ^(UIView *view) {
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        [delegate detach];
        [delegates removeObjectForKey:@(viewId)];
        // A close from inside one of the delegate's callbacks returns into it, so both live until the next turn
        dispatch_async(dispatch_get_main_queue(), ^{
            (void) delegate;
            (void) view;
        });
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            engine.unregister(thread, handle);
        }
    });
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = (WKWebView *) mobile_platform_native_view_get(viewId).subviews.firstObject;
        if (webView != nil) {
            if (delegates == nil) {
                delegates = [NSMutableDictionary dictionary];
            }
            delegates[@(viewId)] = [[MobilefxWebDelegate alloc] initWithHandle:handle webView:webView];
            applyInspectable(webView);
        }
    });
    return viewId;
}

// Main thread: fails the load of a URL that does not parse, started first, so the load fails as one that ran, unless
// the start closed the view
static void failInvalidUrl(MobilefxWebDelegate *delegate, NSString *string) {
    void *thread = threadOf(delegate);
    if (thread != NULL) {
        engine.loadStarted(thread, delegate.handle, mobile_platform_utf8(string));
        if (delegate.handle != NULL) {
            engine.loadFailed(thread, delegate.handle, 0, mobile_platform_utf8(string), "Invalid URL", 2,
                    NSURLErrorBadURL);
        }
    }
}

// WebEngine.load0 in the image calls this from any thread, the headers a JSON object or NULL, a URL that does not
// parse fails the load
void mobilefx_web_load(int viewId, const char *url, const char *headers) {
    NSString *string = mobile_platform_copy_string(url);
    NSString *headerString = mobile_platform_copy_string(headers);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        NSURL *parsed = string == nil ? nil : [NSURL URLWithString:string];
        if (delegate == nil) {
            return;
        }
        if (parsed == nil) {
            failInvalidUrl(delegate, string);
            return;
        }
        NSMutableURLRequest *request = [NSMutableURLRequest requestWithURL:parsed];
        NSData *headerData = [headerString dataUsingEncoding:NSUTF8StringEncoding];
        id fields = headerData == nil ? nil : [NSJSONSerialization JSONObjectWithData:headerData options:0 error:nil];
        if ([fields isKindOfClass:NSDictionary.class]) {
            [fields enumerateKeysAndObjectsUsingBlock:^(id name, id value, BOOL *stop) {
                if ([value isKindOfClass:NSString.class]) {
                    [request setValue:value forHTTPHeaderField:name];
                }
            }];
        }
        [delegate loadOwn:request];
    });
}

// WebEngine.post0 in the image calls this from any thread: a form post of the length bytes of the body, a URL that
// does not parse fails the load
void mobilefx_web_post(int viewId, const char *url, const char *body, int length) {
    NSString *string = mobile_platform_copy_string(url);
    NSData *data = [NSData dataWithBytes:body length:(NSUInteger) length];
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        NSURL *parsed = string == nil ? nil : [NSURL URLWithString:string];
        if (delegate == nil) {
            return;
        }
        if (parsed == nil) {
            failInvalidUrl(delegate, string);
            return;
        }
        NSMutableURLRequest *request = [NSMutableURLRequest requestWithURL:parsed];
        request.HTTPMethod = @"POST";
        request.HTTPBody = data;
        [request setValue:@"application/x-www-form-urlencoded" forHTTPHeaderField:@"Content-Type"];
        [delegate loadOwn:request];
    });
}

// WebEngine.loadContent0 in the image calls this from any thread: text/html as a string, anything else as
// UTF-8 data, whose base URL may not be nil and is about:blank without one
void mobilefx_web_load_content(int viewId, const char *content, const char *mimeType, const char *baseUrl) {
    NSString *contentString = mobile_platform_copy_string(content);
    NSString *mimeString = mobile_platform_copy_string(mimeType);
    NSString *baseString = mobile_platform_copy_string(baseUrl);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        WKWebView *webView = delegate.webView;
        if (webView == nil || contentString == nil || mimeString == nil) {
            return;
        }
        NSURL *base = baseString == nil ? nil : [NSURL URLWithString:baseString];
        BOOL html = [mimeString caseInsensitiveCompare:@"text/html"] == NSOrderedSame;
        [delegate loadOwnWith:^WKNavigation *(WKWebView *view) {
            if (html) {
                return [view loadHTMLString:contentString baseURL:base];
            }
            return [view loadData:[contentString dataUsingEncoding:NSUTF8StringEncoding] MIMEType:mimeString
                    characterEncodingName:@"UTF-8" baseURL:base ?: [NSURL URLWithString:@"about:blank"]];
        }];
    });
}

// WebEngine.reload0 in the image calls this from any thread
void mobilefx_web_reload(int viewId) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        if (delegate == nil) {
            return;
        }
        WKNavigation *navigation = [delegate.webView reload];
        if (navigation != nil) {
            delegate.latest = navigation;
            return;
        }
        // nothing to reload, so end the load the image already started
        void *thread = threadOf(delegate);
        if (thread != NULL) {
            engine.loadFailed(thread, delegate.handle, 1, urlString(delegate.webView), "",
                    2, NSURLErrorCancelled);
        }
    });
}

// WebEngine.go0 in the image calls this from any thread, back for -1 and forward for 1, nothing without a page there
void mobilefx_web_go(int viewId, int direction) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        if (direction < 0) {
            delegate.latest = [delegate.webView goBack] ?: delegate.latest;
        } else {
            delegate.latest = [delegate.webView goForward] ?: delegate.latest;
        }
    });
}

// WebEngine.stop0 in the image calls this from any thread
void mobilefx_web_stop(int viewId) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId).webView stopLoading];
    });
}

// WebEngine.setJavaScriptEnabled0 in the image calls this from any thread, for the next navigation on
void mobilefx_web_set_javascript_enabled(int viewId, int enabled) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).javaScriptEnabled = enabled != 0;
    });
}

// WebEngine.setAutoplay0 in the image calls this from any thread
void mobilefx_web_set_autoplay(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).autoplay = on != 0;
    });
}

// WebEngine.setAssets0 in the image calls this from any thread
void mobilefx_web_set_assets(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).assets = on != 0;
    });
}

// WebEngine.setUserAgent0 in the image calls this from any thread, NULL for WebKit's own
void mobilefx_web_set_user_agent(int viewId, const char *ua) {
    NSString *string = mobile_platform_copy_string(ua);
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).webView.customUserAgent = string;
    });
}

// WebEngine.setBackground0 in the image calls this from any thread. Never opaque: an opaque web view draws white
// under the page instead of this color
void mobilefx_web_set_background(int viewId, int argb) {
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = delegateOf(viewId).webView;
        unsigned int alpha = ((unsigned int) argb >> 24) & 0xff;
        UIColor *color = [UIColor colorWithRed:((argb >> 16) & 0xff) / 255.0 green:((argb >> 8) & 0xff) / 255.0
                                          blue:(argb & 0xff) / 255.0 alpha:alpha / 255.0];
        webView.opaque = NO;
        webView.backgroundColor = color;
        webView.scrollView.backgroundColor = color;
        webView.underPageBackgroundColor = color;
    });
}

// WebEngine.setFontScale0 in the image calls this from any thread
void mobilefx_web_set_font_scale(int viewId, double scale) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).fontScale = scale;
    });
}

// The result as JSON, NULL for undefined and null or one JSON cannot hold
static NSString *jsonOf(id result) {
    if (result == nil || result == [NSNull null]) {
        return nil;
    }
    NSData *data = [NSJSONSerialization dataWithJSONObject:result options:NSJSONWritingFragmentsAllowed error:nil];
    return data == nil ? nil : [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding];
}

// Hands the result of call to the image while the delegate is attached, json and error NULL for nil
static void scriptResult(MobilefxWebDelegate *delegate, long long call, NSString *json, NSString *error) {
    void *thread = threadOf(delegate);
    if (thread != NULL) {
        engine.scriptResult(thread, delegate.handle, call, json == nil ? NULL : json.UTF8String,
                error == nil ? NULL : mobile_platform_utf8(error));
    }
}

// WebEngine.executeScript0 in the image calls this from any thread, and the result of call follows on the main
// thread unless the view closes first
void mobilefx_web_execute_script(int viewId, long long call, const char *script) {
    NSString *string = mobile_platform_copy_string(script);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        WKWebView *webView = delegate.webView;
        if (webView == nil) {
            return;
        }
        [webView evaluateJavaScript:string ?: @"" completionHandler:^(id result, NSError *error) {
            if (error != nil) {
                NSString *message = error.userInfo[@"WKJavaScriptExceptionMessage"];
                scriptResult(delegate, call, nil, [message isKindOfClass:NSString.class] ? message : error.localizedDescription);
            } else {
                scriptResult(delegate, call, jsonOf(result), nil);
            }
        }];
    });
}

// WebEngine.setFunctions0 in the image calls this from any thread: the document start script of window.app
// for the pages loaded afterwards, NULL to remove it and its channel
void mobilefx_web_set_functions(int viewId, const char *script) {
    NSString *string = mobile_platform_copy_string(script);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setFunctions:string];
    });
}

// WebEngine.functionResult0 in the image calls this from any thread, once per call, NULL for undefined. An
// unknown or answered call does nothing
void mobilefx_web_function_result(int viewId, long long call, const char *reply) {
    NSString *string = mobile_platform_copy_string(reply);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answer:call reply:string];
    });
}

// WebEngine.setDialogHandler0 in the image calls this from any thread: nonzero while the image answers alert,
// confirm and prompt, the platform's dialog shows otherwise
void mobilefx_web_set_dialog_handlers(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).dialogHandlers = on;
    });
}

// WebEngine.dialogResult0 in the image calls this from any thread, once per call, text only for a prompt's
// OK. An unknown or answered call does nothing
void mobilefx_web_dialog_result(int viewId, long long call, int ok, const char *text) {
    NSString *string = mobile_platform_copy_string(text);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerDialog:call ok:ok != 0 text:string];
    });
}

// WebEngine.setNavigationHandler0 in the image calls this from any thread: whether the image decides the
// main-frame navigations the page starts
void mobilefx_web_set_navigation_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).navigationHandler = on != 0;
    });
}

// WebEngine.navigationResult0 in the image calls this from any thread, once per call. An unknown or answered
// call does nothing
void mobilefx_web_navigation_result(int viewId, long long call, int allow) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerNavigation:call allow:allow != 0];
    });
}

// WebEngine.setPermissionHandler0 in the image calls this from any thread: whether the image answers the camera
// and microphone requests of the page, else WebKit asks the user
void mobilefx_web_set_permission_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).permissionHandler = on != 0;
    });
}

// WebEngine.permissionResult0 in the image calls this from any thread, once per call. An unknown or answered
// call does nothing
void mobilefx_web_permission_result(int viewId, long long call, int granted) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerPermission:call granted:granted != 0];
    });
}

// WebEngine.setHttpAuthHandler0 in the image calls this from any thread: whether the image answers the servers'
// logins, else a login takes a remembered credential on the first try or loads the server's 401 page
void mobilefx_web_set_http_auth_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).httpAuthHandler = on != 0;
    });
}

// WebEngine.httpAuthResult0 in the image calls this from any thread, once per call, user and password only with
// ok. An unknown or answered call does nothing
void mobilefx_web_http_auth_result(int viewId, long long call, int ok, const char *user, const char *password) {
    NSString *user0 = ok != 0 ? mobile_platform_copy_string(user) : nil;
    NSString *password0 = mobile_platform_copy_string(password);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerHttpAuth:call user:user0 password:password0];
    });
}

// WebEngine.setInspectable0 in the image calls this from any thread: whether Safari's Web Inspector may attach to
// the views there are and the ones created afterwards
void mobilefx_web_set_inspectable(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        inspectable = on != 0;
        for (MobilefxWebDelegate *delegate in delegates.allValues) {
            applyInspectable(delegate.webView);
        }
    });
}

// WebEngine.setConsoleHandler0 in the image calls this from any thread: whether the image hears the page's console
void mobilefx_web_set_console_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setConsoleHandler:on != 0];
    });
}

// WebEngine.setScrollHandler0 in the image calls this from any thread: whether the image hears the page's scrolls
void mobilefx_web_set_scroll_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setScrollHandler:on != 0];
    });
}

// Hands the end of call to the image
static void dataDone(long long call, BOOL ok) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onDataDone(thread, call, ok ? 1 : 0);
    }
}

// WebData.getCookies0 in the image calls this from any thread, and the JSON of every cookie of the store
// every view uses follows on the main thread, NULL if it fails. The image filters by url, which is unused here
void mobilefx_web_get_cookies(long long call, const char *url, OnCookies cookiesUpcall) {
    onCookies = cookiesUpcall;
    dispatch_async(dispatch_get_main_queue(), ^{
        [WKWebsiteDataStore.defaultDataStore.httpCookieStore getAllCookies:^(NSArray<NSHTTPCookie *> *cookies) {
            NSMutableArray *list = [NSMutableArray arrayWithCapacity:cookies.count];
            for (NSHTTPCookie *cookie in cookies) {
                NSMutableDictionary *entry = [@{@"name": cookie.name, @"value": cookie.value, @"domain": cookie.domain,
                        @"path": cookie.path, @"secure": @(cookie.secure), @"httpOnly": @(cookie.HTTPOnly)} mutableCopy];
                if (cookie.expiresDate != nil) {
                    entry[@"expires"] = @((long long) cookie.expiresDate.timeIntervalSince1970);
                }
                [list addObject:entry];
            }
            NSData *data = [NSJSONSerialization dataWithJSONObject:list options:0 error:nil];
            NSString *json = data == nil ? nil : [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding];
            void *thread = mobile_platform_thread();
            if (thread != NULL) {
                onCookies(thread, call, json == nil ? NULL : json.UTF8String);
            }
        }];
    });
}

// WebData.setCookie0 in the image calls this from any thread with one Set-Cookie line, and the end of call
// follows on the main thread once every cookie it parses is stored, not ok if it parses none
void mobilefx_web_set_cookie(long long call, const char *url, const char *setCookie, OnDataDone dataDoneUpcall) {
    onDataDone = dataDoneUpcall;
    NSString *urlString = mobile_platform_copy_string(url);
    NSString *line = mobile_platform_copy_string(setCookie);
    dispatch_async(dispatch_get_main_queue(), ^{
        NSURL *nsUrl = urlString == nil ? nil : [NSURL URLWithString:urlString];
        NSArray<NSHTTPCookie *> *cookies = nsUrl == nil || line == nil ? @[]
                : [NSHTTPCookie cookiesWithResponseHeaderFields:@{@"Set-Cookie": line} forURL:nsUrl];
        if (cookies.count == 0) {
            dataDone(call, NO);
            return;
        }
        dispatch_group_t group = dispatch_group_create();
        for (NSHTTPCookie *cookie in cookies) {
            dispatch_group_enter(group);
            [WKWebsiteDataStore.defaultDataStore.httpCookieStore setCookie:cookie completionHandler:^{
                dispatch_group_leave(group);
            }];
        }
        dispatch_group_notify(group, dispatch_get_main_queue(), ^{
            dataDone(call, YES);
        });
    });
}

// WebData.clearData0 in the image calls this from any thread with the kinds to remove (1 cookies, 2 cache,
// 4 storage), and the end of call follows on the main thread
void mobilefx_web_clear_data(long long call, int types, OnDataDone dataDoneUpcall) {
    onDataDone = dataDoneUpcall;
    dispatch_async(dispatch_get_main_queue(), ^{
        NSMutableSet<NSString *> *kinds = [NSMutableSet set];
        if (types & 1) {
            [kinds addObject:WKWebsiteDataTypeCookies];
        }
        if (types & 2) {
            [kinds addObjectsFromArray:@[WKWebsiteDataTypeDiskCache, WKWebsiteDataTypeMemoryCache,
                    WKWebsiteDataTypeFetchCache]];
        }
        if (types & 4) {
            [kinds addObjectsFromArray:@[WKWebsiteDataTypeLocalStorage, WKWebsiteDataTypeSessionStorage,
                    WKWebsiteDataTypeIndexedDBDatabases, WKWebsiteDataTypeWebSQLDatabases,
                    WKWebsiteDataTypeServiceWorkerRegistrations]];
        }
        [WKWebsiteDataStore.defaultDataStore removeDataOfTypes:kinds modifiedSince:NSDate.distantPast
                completionHandler:^{
            dataDone(call, YES);
        }];
    });
}
