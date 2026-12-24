// iOS natives of WebView, linked into the image: a WKWebView per view. Its delegate calls back into
// the image on the main thread.

#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobilefx_web_create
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

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them.
// Every upcall comes from a view made by a create, so none runs before the first create sets them
static EngineUpcalls engine;

// Entry points of the image, passed by the WebData natives. They are separate from the upcalls of the engine, since
// WebData needs no web view
typedef void (*OnCookies)(void *thread, long long call, const char *json);
typedef void (*OnDataDone)(void *thread, long long call, int ok);

// Function pointers into the image, the same as for the engine. They are set before each WebData native starts its work
static OnCookies onCookies;
static OnDataDone onDataDone;

// The name of the message handler for the function channel
static NSString *const FUNCTIONS = @"__mobilefx";

// The name of the message handler for the console, and the document start script that wraps console.log, debug, info,
// warn, and error once per page. While the handler is registered, the wrapped functions post their level 0 to 4 and
// message to it. The script also posts uncaught errors and rejections as errors, in the same words as Chromium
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

// The KVO context of the scroll views while the image listens to their scrolls
static void *const SCROLLED = (void *) &SCROLLED;

// The web view properties each delegate observes
static NSArray<NSString *> *observedKeys(void) {
    return @[@"title", @"URL", @"estimatedProgress", @"canGoBack", @"canGoForward"];
}

// The scroll view properties that are observed while the image listens to the scrolls of the page. The offset is
// divided by the zoom. The zoom is observed as well, since it can change without changing the offset
static NSArray<NSString *> *scrollKeys(void) {
    return @[@"contentOffset", @"zoomScale"];
}

// A localized string of UIKit, or the key if UIKit does not have the string
static NSString *uikitString(NSString *key) {
    return [[NSBundle bundleForClass:UIApplication.class] localizedStringForKey:key value:key table:nil];
}

// The URL of the web view, "" for none
static const char *urlString(WKWebView *webView) {
    return mobile_platform_utf8(webView.URL.absoluteString);
}

// Main thread only: the navigation delegate, UI delegate, and observer of one view, held weakly by the web view. It
// also handles the messages of the functions and the console, so the content controller holds it until detach removes
// the handlers
@interface MobileFxWebDelegate : NSObject <WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandlerWithReply,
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
- (void)loadFromAppWith:(WKNavigation *(^)(WKWebView *))load;
- (void)answerPermission:(long long)call granted:(BOOL)granted;
- (void)answerHttpAuth:(long long)call user:(NSString *)user password:(NSString *)password;
@end

// Main thread only, by view id
static NSMutableDictionary<NSNumber *, MobileFxWebDelegate *> *delegates;

// The delegate of an id, nil for none and once closed
static MobileFxWebDelegate *delegateOf(int viewId) {
    return delegates[@(viewId)];
}

// The image thread for an upcall of a delegate, NULL without one and once it is detached
static void *threadOf(MobileFxWebDelegate *delegate) {
    return delegate.handle == NULL ? NULL : mobile_platform_thread();
}

// Main thread only: whether Safari's Web Inspector may attach to every view
static BOOL inspectable;

// WebKit has this setting for each view, on iOS 16.4 and later
static void applyInspectable(WKWebView *webView) {
    if (@available(iOS 16.4, *)) {
        webView.inspectable = inspectable;
    }
}

// Main thread only: the files of the asset origin app://localhost for one view, answered by the image inside each
// request. The configuration of the web view holds the handler, so the handler holds the delegate weakly
@interface MobileFxWebAssetHandler : NSObject <WKURLSchemeHandler>
@property (nonatomic, weak) MobileFxWebDelegate *delegate;
@end

// The reply of the image to one asset request. body and mimeType are nil if there is no file
@interface MobileFxWebAssetReply : NSObject
@property (nonatomic) NSData *body;
@property (nonatomic) NSString *mimeType;
@end

@implementation MobileFxWebAssetReply
@end

@implementation MobileFxWebAssetHandler

// Answers with the whole file or a 404. Text is sent as UTF-8
- (void)webView:(WKWebView *)webView startURLSchemeTask:(id<WKURLSchemeTask>)task {
    MobileFxWebDelegate *delegate = _delegate;
    void *thread = threadOf(delegate);
    NSURL *url = task.request.URL;
    MobileFxWebAssetReply *reply = [[MobileFxWebAssetReply alloc] init];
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

// There is nothing to stop, because every request is already answered when it starts
- (void)webView:(WKWebView *)webView stopURLSchemeTask:(id<WKURLSchemeTask>)task {
}

@end

// The reply of the image, called directly inside the asset upcall. The content is copied before this returns
void mobilefx_web_asset_reply(void *request, const char *mimeType, const char *bytes, int length) {
    MobileFxWebAssetReply *reply = (__bridge MobileFxWebAssetReply *) request;
    reply.body = [NSData dataWithBytes:bytes length:(NSUInteger) length];
    reply.mimeType = mobile_platform_copy_string(mimeType);
}

// The configuration of a new web view. Media waits for a tap unless autoplay is on, and assets may be nil
static WKWebViewConfiguration *createConfiguration(BOOL autoplay, MobileFxWebAssetHandler *assets) {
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

@implementation MobileFxWebDelegate {
    WKUserScript *_functions;
    // repeats the last load of the app in a new view, until the page navigates elsewhere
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
    [self releaseWebView];
    [self setFunctions:nil];
    [self setConsoleHandler:NO];
}

// Called on the main thread by detach and by an autoplay or assets change. Releases the web view with its open calls
- (void)releaseWebView {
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
    [self cancelOpenCalls];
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

// WebKit only reads the media setting and the scheme handlers when a view is created, so a change needs a new web view.
// It gets the scripts, user agent, and background of the old one, and loads the current page with a new history. If the
// page still is the last load of the app, that load is repeated as it was made, otherwise the URL is loaded
- (void)replaceWebView {
    WKWebView *old = _webView;
    NSURL *url = old.URL;
    BOOL own = _ownReplay != nil && _ownCurrent;
    [self releaseWebView];
    MobileFxWebAssetHandler *assets = nil;
    if (_assets) {
        assets = [[MobileFxWebAssetHandler alloc] init];
        assets.delegate = self;
    }
    WKWebViewConfiguration *configuration = createConfiguration(_autoplay, assets);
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
        // the new view starts empty, and whatever it loads next reports its own title and offset
        engine.backForward(thread, _handle, NO, NO);
        engine.title(thread, _handle, "");
        if (_scrollHandler) {
            engine.scroll(thread, _handle, 0, 0);
        }
    }
    if (own) {
        [self loadFromAppWith:_ownReplay];
    } else if (url != nil) {
        [self loadFromApp:[NSURLRequest requestWithURL:url]];
    }
}

// Called on the main thread by releaseWebView and for the terminated content process
- (void)cancelOpenCalls {
    // WebKit raises an exception if the completion handler of a dialog is never called
    if (_dialog != nil) {
        [_dialog dismissViewControllerAnimated:NO completion:nil];
        [self closeDialog:NO];
    }
    for (void (^answer)(BOOL, NSString *) in _dialogs.allValues) {
        answer(NO, nil);
    }
    [_dialogs removeAllObjects];
    // WebKit also raises an exception if the decision handler of a navigation is never called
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
static WKUserScript *createDocumentStartScript(NSString *source) {
    return [[WKUserScript alloc] initWithSource:source injectionTime:WKUserScriptInjectionTimeAtDocumentStart
            forMainFrameOnly:YES inContentWorld:WKContentWorld.pageWorld];
}

// WebKit cannot remove a single script, so the functions, the text size, and the console are added again together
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
    _console = on ? createDocumentStartScript(CONSOLE_SCRIPT) : nil;
    [self updateUserScripts];
}

// WebKit is the delegate of the scroll view, so the offset is observed instead. This only happens while on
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
    _functions = script == nil ? nil : createDocumentStartScript(script);
    [self updateUserScripts];
}

// WebKit has no text zoom, so the text size adjust of the root element is used instead. 1.0 leaves the page unchanged
- (void)setFontScale:(double)scale {
    _fontScale = scale;
    NSString *style = scale == 1.0
            ? @"document.documentElement.style.removeProperty('-webkit-text-size-adjust')"
            : [NSString stringWithFormat:@"document.documentElement.style.setProperty('-webkit-text-size-adjust', "
                    "'%g%%', 'important')", scale * 100];
    _textSize = scale == 1.0 ? nil : createDocumentStartScript(style);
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
            // the top of the page is at -adjustedContentInset.top, under the bars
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
    __weak MobileFxWebDelegate *weakSelf = self;
    void (^decide)(BOOL) = ^(BOOL allow) {
        if (target == nil) {
            decisionHandler(WKNavigationActionPolicyCancel, preferences);
            if (allow) {
                [weakSelf loadFromApp:request];
            }
        } else {
            decisionHandler(allow ? WKNavigationActionPolicyAllow : WKNavigationActionPolicyCancel, preferences);
            MobileFxWebDelegate *strongSelf = weakSelf;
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

// Called on the main thread by the policy decision and the loads of the image. The navigation handler is not asked
// about this load
- (void)loadFromApp:(NSURLRequest *)request {
    NSURLRequest *copy = [request copy];
    [self loadFromAppWith:^WKNavigation *(WKWebView *webView) {
        return [webView loadRequest:copy];
    }];
}

- (void)loadFromAppWith:(WKNavigation *(^)(WKWebView *))load {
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

- (void)sendLoadFailed:(WKNavigation *)navigation error:(NSError *)error {
    void *thread = threadOf(self);
    if (thread != NULL) {
        // a navigation canceled by the policy fails as frame load interrupted
        BOOL cancelled = ([error.domain isEqualToString:NSURLErrorDomain] && error.code == NSURLErrorCancelled)
                || ([error.domain isEqualToString:@"WebKitErrorDomain"] && error.code == 102);
        // a load replaced by a newer one is canceled too, and the newer one keeps loading
        if (cancelled && navigation != _latest) {
            return;
        }
        // the domain 2 for NSURLErrorDomain, 3 for any other
        int domain = [error.domain isEqualToString:NSURLErrorDomain] ? 2 : 3;
        // a provisional failure leaves the view on the previous page, and the error includes the url that failed
        id failing = error.userInfo[NSURLErrorFailingURLErrorKey];
        const char *url = [failing isKindOfClass:NSURL.class] ? mobile_platform_utf8(((NSURL *) failing).absoluteString)
                : urlString(_webView);
        engine.loadFailed(thread, _handle, cancelled, url,
                mobile_platform_utf8(error.localizedDescription), domain, (int) error.code);
    }
}

- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    [self sendLoadFailed:navigation error:error];
}

- (void)webView:(WKWebView *)webView didFailNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    [self sendLoadFailed:navigation error:error];
}

// Called by the navigation delegate on the main thread once the response of a navigation arrived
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
    // An error without a body to show, such as an empty 401, counts as a page of the server and not as a download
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

// Called by the navigation delegate on the main thread. The page is gone, together with the open calls of its dialogs,
// navigations, and permissions
- (void)webViewWebContentProcessDidTerminate:(WKWebView *)webView {
    [self cancelOpenCalls];
    void *thread = threadOf(self);
    if (thread != NULL) {
        engine.processGone(thread, _handle);
    }
}

// Called by the UI delegate on the main thread. The image gets the dialog if it handles dialogs, otherwise UIKit's
// dialog shows
- (void)handleDialog:(int)kind message:(NSString *)message defaultText:(NSString *)defaultText frame:(WKFrameInfo *)frame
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

// The dialog of the platform, presented from the topmost controller in the window of the view. It is canceled if there
// is no controller or if another dialog is open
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
    __weak MobileFxWebDelegate *weakSelf = self;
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

// Called on the main thread by the actions of the platform dialog and by cancelOpenCalls, once the dialog is gone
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
    [self handleDialog:0 message:message defaultText:nil frame:frame answer:^(BOOL ok, NSString *text) {
        completionHandler();
    }];
}

- (void)webView:(WKWebView *)webView runJavaScriptConfirmPanelWithMessage:(NSString *)message
        initiatedByFrame:(WKFrameInfo *)frame completionHandler:(void (^)(BOOL))completionHandler {
    [self handleDialog:1 message:message defaultText:nil frame:frame answer:^(BOOL ok, NSString *text) {
        completionHandler(ok);
    }];
}

- (void)webView:(WKWebView *)webView runJavaScriptTextInputPanelWithPrompt:(NSString *)prompt
        defaultText:(NSString *)defaultText initiatedByFrame:(WKFrameInfo *)frame
        completionHandler:(void (^)(NSString *))completionHandler {
    [self handleDialog:2 message:prompt defaultText:defaultText frame:frame answer:^(BOOL ok, NSString *text) {
        completionHandler(ok ? text : nil);
    }];
}

// Called by the UI delegate on the main thread. The image gets the request if it handles permissions, otherwise WebKit
// asks the user
- (void)webView:(WKWebView *)webView requestMediaCapturePermissionForOrigin:(WKSecurityOrigin *)origin
        initiatedByFrame:(WKFrameInfo *)frame type:(WKMediaCaptureType)type
        decisionHandler:(void (^)(WKPermissionDecision))decisionHandler {
    // iOS ends the app if a capture starts without a reason in the Info.plist, so without that reason a page cannot ask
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

// Called by the navigation delegate on the main thread. The image gets a login if it handles logins. Otherwise a
// remembered login is used on the first try. Without one, the page that the server sends for a missing login loads.
// Server trust and client certificates get the default handling of WebKit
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

// Called by WebEngine.create0 from any thread. Returns the id of a new web view. The delegate attaches on the main
// queue after the block that adds the view, and calls back with handle. Closing the view first detaches the observers
// and the delegate, and ends with the unregister of handle
int mobilefx_web_create(void *handle, const EngineUpcalls *upcalls) {
    engine = *upcalls;
    __block int viewId = 0;
    viewId = mobile_platform_native_view_add(^UIView *{
        // The web view fills a plain view, so an autoplay or assets change can swap it
        UIView *container = [[UIView alloc] initWithFrame:CGRectZero];
        WKWebView *webView = [[WKWebView alloc] initWithFrame:container.bounds configuration:createConfiguration(NO,
                nil)];
        webView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
        [container addSubview:webView];
        return container;
    }, ^(UIView *view) {
        MobileFxWebDelegate *delegate = delegateOf(viewId);
        [delegate detach];
        [delegates removeObjectForKey:@(viewId)];
        // A close from inside a callback of the delegate returns into that callback, so the delegate and the view stay
        // alive until the next turn of the main queue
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
            delegates[@(viewId)] = [[MobileFxWebDelegate alloc] initWithHandle:handle webView:webView];
            applyInspectable(webView);
        }
    });
    return viewId;
}

// Main thread only. Reports the start and then the failure of a load, because the URL does not parse. The failure is
// not sent if the app closed the view when it was told about the start
static void failInvalidUrl(MobileFxWebDelegate *delegate, NSString *string) {
    void *thread = threadOf(delegate);
    if (thread != NULL) {
        engine.loadStarted(thread, delegate.handle, mobile_platform_utf8(string));
        if (delegate.handle != NULL) {
            engine.loadFailed(thread, delegate.handle, 0, mobile_platform_utf8(string), "Invalid URL", 2,
                    NSURLErrorBadURL);
        }
    }
}

// Called by WebEngine.load0 from any thread, with the headers as a JSON object or NULL. A URL that does not
// parse fails the load
void mobilefx_web_load(int viewId, const char *url, const char *headers) {
    NSString *string = mobile_platform_copy_string(url);
    NSString *headerString = mobile_platform_copy_string(headers);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxWebDelegate *delegate = delegateOf(viewId);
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
        [delegate loadFromApp:request];
    });
}

// Called by WebEngine.post0 from any thread. Posts length bytes of the body as a form. A URL that does not parse fails
// the load
void mobilefx_web_post(int viewId, const char *url, const char *body, int length) {
    NSString *string = mobile_platform_copy_string(url);
    NSData *data = [NSData dataWithBytes:body length:(NSUInteger) length];
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxWebDelegate *delegate = delegateOf(viewId);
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
        [delegate loadFromApp:request];
    });
}

// Called by WebEngine.loadContent0 from any thread. text/html loads as a string and anything else as UTF-8 data. The
// base URL of data may not be nil, so it is about:blank if there is none
void mobilefx_web_load_content(int viewId, const char *content, const char *mimeType, const char *baseUrl) {
    NSString *contentString = mobile_platform_copy_string(content);
    NSString *mimeString = mobile_platform_copy_string(mimeType);
    NSString *baseString = mobile_platform_copy_string(baseUrl);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxWebDelegate *delegate = delegateOf(viewId);
        WKWebView *webView = delegate.webView;
        if (webView == nil || contentString == nil || mimeString == nil) {
            return;
        }
        NSURL *base = baseString == nil ? nil : [NSURL URLWithString:baseString];
        BOOL html = [mimeString caseInsensitiveCompare:@"text/html"] == NSOrderedSame;
        [delegate loadFromAppWith:^WKNavigation *(WKWebView *view) {
            if (html) {
                return [view loadHTMLString:contentString baseURL:base];
            }
            return [view loadData:[contentString dataUsingEncoding:NSUTF8StringEncoding] MIMEType:mimeString
                    characterEncodingName:@"UTF-8" baseURL:base ?: [NSURL URLWithString:@"about:blank"]];
        }];
    });
}

// Called by WebEngine.reload0 from any thread
void mobilefx_web_reload(int viewId) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxWebDelegate *delegate = delegateOf(viewId);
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

// Called by WebEngine.go0 from any thread, back for -1 and forward for 1. Nothing without a page in that direction
void mobilefx_web_go(int viewId, int direction) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxWebDelegate *delegate = delegateOf(viewId);
        if (direction < 0) {
            delegate.latest = [delegate.webView goBack] ?: delegate.latest;
        } else {
            delegate.latest = [delegate.webView goForward] ?: delegate.latest;
        }
    });
}

// Called by WebEngine.stop0 from any thread
void mobilefx_web_stop(int viewId) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId).webView stopLoading];
    });
}

// Called by WebEngine.setJavaScriptEnabled0 from any thread, for the next navigation onward
void mobilefx_web_set_javascript_enabled(int viewId, int enabled) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).javaScriptEnabled = enabled != 0;
    });
}

// Called by WebEngine.setAutoplay0 from any thread
void mobilefx_web_set_autoplay(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).autoplay = on != 0;
    });
}

// Called by WebEngine.setAssets0 from any thread
void mobilefx_web_set_assets(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).assets = on != 0;
    });
}

// Called by WebEngine.setUserAgent0 from any thread, NULL for the default of WebKit
void mobilefx_web_set_user_agent(int viewId, const char *ua) {
    NSString *string = mobile_platform_copy_string(ua);
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).webView.customUserAgent = string;
    });
}

// Called by WebEngine.setBackground0 from any thread. Never opaque, since an opaque web view draws white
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

// Called by WebEngine.setFontScale0 from any thread
void mobilefx_web_set_font_scale(int viewId, double scale) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).fontScale = scale;
    });
}

// The result as JSON. NULL for undefined, null, or a value JSON cannot hold
static NSString *jsonOf(id result) {
    if (result == nil || result == [NSNull null]) {
        return nil;
    }
    NSData *data = [NSJSONSerialization dataWithJSONObject:result options:NSJSONWritingFragmentsAllowed error:nil];
    return data == nil ? nil : [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding];
}

// Sends the result of the call to the image if the delegate is still attached. json and error are NULL for nil
static void sendScriptResult(MobileFxWebDelegate *delegate, long long call, NSString *json, NSString *error) {
    void *thread = threadOf(delegate);
    if (thread != NULL) {
        engine.scriptResult(thread, delegate.handle, call, json == nil ? NULL : json.UTF8String,
                error == nil ? NULL : mobile_platform_utf8(error));
    }
}

// Called by WebEngine.executeScript0 from any thread. The result of call follows on the main
// thread unless the view closes first
void mobilefx_web_execute_script(int viewId, long long call, const char *script) {
    NSString *string = mobile_platform_copy_string(script);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxWebDelegate *delegate = delegateOf(viewId);
        WKWebView *webView = delegate.webView;
        if (webView == nil) {
            return;
        }
        [webView evaluateJavaScript:string ?: @"" completionHandler:^(id result, NSError *error) {
            if (error != nil) {
                NSString *message = error.userInfo[@"WKJavaScriptExceptionMessage"];
                sendScriptResult(delegate, call, nil, [message isKindOfClass:NSString.class] ? message : error.localizedDescription);
            } else {
                sendScriptResult(delegate, call, jsonOf(result), nil);
            }
        }];
    });
}

// Called by WebEngine.setFunctions0 from any thread: the document start script of window.app
// for the pages loaded afterwards, NULL to remove it and its channel
void mobilefx_web_set_functions(int viewId, const char *script) {
    NSString *string = mobile_platform_copy_string(script);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setFunctions:string];
    });
}

// Called by WebEngine.functionResult0 from any thread, once per call, NULL for undefined. An
// unknown or answered call does nothing
void mobilefx_web_function_result(int viewId, long long call, const char *reply) {
    NSString *string = mobile_platform_copy_string(reply);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answer:call reply:string];
    });
}

// Called by WebEngine.setDialogHandler0 from any thread: nonzero while the image answers alert,
// confirm, and prompt. Otherwise the platform dialog shows
void mobilefx_web_set_dialog_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).dialogHandlers = on;
    });
}

// Called by WebEngine.dialogResult0 from any thread, once per call. The text is only used for the
// OK of a prompt. An unknown or answered call does nothing
void mobilefx_web_dialog_result(int viewId, long long call, int ok, const char *text) {
    NSString *string = mobile_platform_copy_string(text);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerDialog:call ok:ok != 0 text:string];
    });
}

// Called by WebEngine.setNavigationHandler0 from any thread: whether the image decides the
// main-frame navigations the page starts
void mobilefx_web_set_navigation_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).navigationHandler = on != 0;
    });
}

// Called by WebEngine.navigationResult0 from any thread, once per call. An unknown or answered
// call does nothing
void mobilefx_web_navigation_result(int viewId, long long call, int allow) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerNavigation:call allow:allow != 0];
    });
}

// Called by WebEngine.setPermissionHandler0 from any thread: whether the image answers the camera and microphone
// requests of the page. WebKit asks the user otherwise
void mobilefx_web_set_permission_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).permissionHandler = on != 0;
    });
}

// Called by WebEngine.permissionResult0 from any thread, once per call. An unknown or answered
// call does nothing
void mobilefx_web_permission_result(int viewId, long long call, int granted) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerPermission:call granted:granted != 0];
    });
}

// Called by WebEngine.setHttpAuthHandler0 from any thread: whether the image answers the logins of servers. Otherwise a
// login uses a remembered credential on the first try or loads the 401 page of the server
void mobilefx_web_set_http_auth_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).httpAuthHandler = on != 0;
    });
}

// Called by WebEngine.httpAuthResult0 from any thread, once per call, with user and password only for
// ok. An unknown or answered call does nothing
void mobilefx_web_http_auth_result(int viewId, long long call, int ok, const char *user, const char *password) {
    NSString *user0 = ok != 0 ? mobile_platform_copy_string(user) : nil;
    NSString *password0 = mobile_platform_copy_string(password);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answerHttpAuth:call user:user0 password:password0];
    });
}

// Called by WebEngine.setInspectable0 from any thread: whether Safari's Web Inspector may attach to
// the views there are and the ones created afterwards
void mobilefx_web_set_inspectable(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        inspectable = on != 0;
        for (MobileFxWebDelegate *delegate in delegates.allValues) {
            applyInspectable(delegate.webView);
        }
    });
}

// Called by WebEngine.setConsoleHandler0 from any thread: whether the image receives the console messages of the page
void mobilefx_web_set_console_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setConsoleHandler:on != 0];
    });
}

// Called by WebEngine.setScrollHandler0 from any thread: whether the image receives the scrolls of the page
void mobilefx_web_set_scroll_handler(int viewId, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setScrollHandler:on != 0];
    });
}

// Tells the image that the call is done
static void sendDataDone(long long call, BOOL ok) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onDataDone(thread, call, ok ? 1 : 0);
    }
}

// Called by WebData.getCookies0 from any thread. The JSON of every cookie in the store used by every view
// follows on the main thread, NULL if it fails. The image filters the cookies by url, so it is unused here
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

// Called by WebData.setCookie0 from any thread with one Set-Cookie line. The end of call follows on
// the main thread once every parsed cookie is stored, not ok if none parses
void mobilefx_web_set_cookie(long long call, const char *url, const char *setCookie, OnDataDone dataDoneUpcall) {
    onDataDone = dataDoneUpcall;
    NSString *urlString = mobile_platform_copy_string(url);
    NSString *line = mobile_platform_copy_string(setCookie);
    dispatch_async(dispatch_get_main_queue(), ^{
        NSURL *nsUrl = urlString == nil ? nil : [NSURL URLWithString:urlString];
        NSArray<NSHTTPCookie *> *cookies = nsUrl == nil || line == nil ? @[]
                : [NSHTTPCookie cookiesWithResponseHeaderFields:@{@"Set-Cookie": line} forURL:nsUrl];
        if (cookies.count == 0) {
            sendDataDone(call, NO);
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
            sendDataDone(call, YES);
        });
    });
}

// Called by WebData.clearData0 from any thread with the kinds to remove (1 cookies, 2 cache,
// 4 storage). The end of call follows on the main thread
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
            sendDataDone(call, YES);
        }];
    });
}
