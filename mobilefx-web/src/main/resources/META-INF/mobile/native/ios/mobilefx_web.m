// iOS natives of WebView, linked into the image: a WKWebView per view, whose delegate calls back into
// the image on the main thread.

#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_web_on_load_started(void *thread, int id, const char *url);
void mobilefx_web_on_progress(void *thread, int id, double progress);
void mobilefx_web_on_load_finished(void *thread, int id, const char *url);
void mobilefx_web_on_load_failed(void *thread, int id, int cancelled, const char *url, const char *message);
void mobilefx_web_on_title(void *thread, int id, const char *title);
void mobilefx_web_on_location(void *thread, int id, const char *url);
void mobilefx_web_on_script_result(void *thread, int id, long long call, const char *json, const char *error);
void mobilefx_web_on_function_call(void *thread, int id, long long call, const char *message);
void mobilefx_web_on_history(void *thread, int id, const char *json);

// The name of the function channel's message handler
static NSString *const FUNCTIONS = @"__mobilefx";

// The KVO context of the delegates
static void *const OBSERVED = (void *) &OBSERVED;

// The web view properties each delegate observes
static NSArray<NSString *> *observedKeys(void) {
    return @[@"title", @"URL", @"estimatedProgress", @"canGoBack", @"canGoForward"];
}

// A copy of a C string, nil for NULL or bytes that are not UTF-8
static NSString *copyString(const char *string) {
    return string == NULL ? nil : [NSString stringWithUTF8String:string];
}

// The bytes of a string for an upcall, "" for nil, which the image copies before they are released
static const char *utf8(NSString *string) {
    return string == nil ? "" : string.UTF8String;
}

// The web view's URL, "" for none
static const char *urlString(WKWebView *webView) {
    return utf8(webView.URL.absoluteString);
}

// Main thread only: the navigation delegate and observer of one view, which the web view holds weakly, and
// the handler of its functions, which the content controller holds until detach removes it
@interface MobilefxWebDelegate : NSObject <WKNavigationDelegate, WKScriptMessageHandlerWithReply>
@property (nonatomic, readonly) int viewId;
@property (nonatomic, readonly) WKWebView *webView;
@property (nonatomic) BOOL javaScriptEnabled;
- (void)setFunctions:(NSString *)script;
- (void)answer:(long long)call reply:(NSString *)reply;
@end

// Main thread only, by view id
static NSMutableDictionary<NSNumber *, MobilefxWebDelegate *> *delegates;

// The delegate of an id, nil for none and once closed
static MobilefxWebDelegate *delegateOf(int viewId) {
    return delegates[@(viewId)];
}

@implementation MobilefxWebDelegate {
    WKUserScript *_functions;
    long long _lastCall;
    NSMutableDictionary<NSNumber *, void (^)(id, NSString *)> *_calls;
    NSString *_lastHistory;
}

- (instancetype)initWithId:(int)viewId webView:(WKWebView *)webView {
    if ((self = [super init])) {
        _viewId = viewId;
        _webView = webView;
        _javaScriptEnabled = YES;
        _calls = [NSMutableDictionary dictionary];
        for (NSString *key in observedKeys()) {
            [webView addObserver:self forKeyPath:key options:NSKeyValueObservingOptionNew context:OBSERVED];
        }
        webView.navigationDelegate = self;
    }
    return self;
}

- (void)detach {
    for (NSString *key in observedKeys()) {
        [_webView removeObserver:self forKeyPath:key context:OBSERVED];
    }
    _webView.navigationDelegate = nil;
    [_webView stopLoading];
    for (void (^reply)(id, NSString *) in _calls.allValues) {
        reply(nil, @"closed");
    }
    [_calls removeAllObjects];
    [self setFunctions:nil];
}

// WebKit has no single script removal, and the functions are the only user script
- (void)setFunctions:(NSString *)script {
    WKUserContentController *controller = _webView.configuration.userContentController;
    if (_functions != nil) {
        [controller removeAllUserScripts];
        if (script == nil) {
            [controller removeScriptMessageHandlerForName:FUNCTIONS contentWorld:WKContentWorld.pageWorld];
        }
    } else if (script != nil) {
        [controller addScriptMessageHandlerWithReply:self contentWorld:WKContentWorld.pageWorld name:FUNCTIONS];
    }
    _functions = script == nil ? nil : [[WKUserScript alloc] initWithSource:script
            injectionTime:WKUserScriptInjectionTimeAtDocumentStart forMainFrameOnly:YES
            inContentWorld:WKContentWorld.pageWorld];
    if (_functions != nil) {
        [controller addUserScript:_functions];
    }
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
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        replyHandler(nil, @"no image thread");
        return;
    }
    long long call = ++_lastCall;
    _calls[@(call)] = replyHandler;
    mobilefx_web_on_function_call(thread, _viewId, call, utf8((NSString *) message.body));
}

- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change
                       context:(void *)context {
    if (context != OBSERVED) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    if ([keyPath isEqualToString:@"title"]) {
        mobilefx_web_on_title(thread, _viewId, utf8(_webView.title));
        [self sendHistory];
    } else if ([keyPath isEqualToString:@"URL"]) {
        mobilefx_web_on_location(thread, _viewId, urlString(_webView));
        [self sendHistory];
    } else if ([keyPath isEqualToString:@"estimatedProgress"]) {
        mobilefx_web_on_progress(thread, _viewId, _webView.estimatedProgress);
    } else {
        [self sendHistory];
    }
}

// The delegate calls this on the main thread: the back-forward list as JSON, sent only when it changed
- (void)sendHistory {
    WKBackForwardList *list = _webView.backForwardList;
    NSMutableArray<WKBackForwardListItem *> *items = [NSMutableArray arrayWithArray:list.backList];
    if (list.currentItem != nil) {
        [items addObject:list.currentItem];
    }
    [items addObjectsFromArray:list.forwardList];
    NSMutableArray *entries = [NSMutableArray arrayWithCapacity:items.count];
    for (WKBackForwardListItem *item in items) {
        NSString *title = item.title;
        [entries addObject:@{@"url": item.URL.absoluteString ?: @"",
                @"title": title.length == 0 ? [NSNull null] : title}];
    }
    NSData *data = [NSJSONSerialization dataWithJSONObject:@{@"index": @(list.backList.count), @"entries": entries}
            options:NSJSONWritingWithoutEscapingSlashes error:nil];
    NSString *json = data == nil ? nil : [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding];
    void *thread = mobile_platform_thread();
    if (json == nil || thread == NULL || [json isEqualToString:_lastHistory]) {
        return;
    }
    _lastHistory = json;
    mobilefx_web_on_history(thread, _viewId, json.UTF8String);
}

// The configuration is copied at creation, so JavaScript is set per navigation and changes with the next one
- (void)webView:(WKWebView *)webView decidePolicyForNavigationAction:(WKNavigationAction *)navigationAction
                                                          preferences:(WKWebpagePreferences *)preferences
                                                      decisionHandler:(void (^)(WKNavigationActionPolicy, WKWebpagePreferences *))decisionHandler {
    preferences.allowsContentJavaScript = _javaScriptEnabled;
    decisionHandler(WKNavigationActionPolicyAllow, preferences);
}

- (void)webView:(WKWebView *)webView didStartProvisionalNavigation:(WKNavigation *)navigation {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobilefx_web_on_load_started(thread, _viewId, urlString(webView));
    }
}

- (void)webView:(WKWebView *)webView didCommitNavigation:(WKNavigation *)navigation {
    [self sendHistory];
}

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobilefx_web_on_load_finished(thread, _viewId, urlString(webView));
    }
    [self sendHistory];
}

- (void)failed:(NSError *)error {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        BOOL cancelled = [error.domain isEqualToString:NSURLErrorDomain] && error.code == NSURLErrorCancelled;
        mobilefx_web_on_load_failed(thread, _viewId, cancelled, urlString(_webView), utf8(error.localizedDescription));
    }
}

- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    [self failed:error];
}

- (void)webView:(WKWebView *)webView didFailNavigation:(WKNavigation *)navigation withError:(NSError *)error {
    [self failed:error];
}

- (void)webViewWebContentProcessDidTerminate:(WKWebView *)webView {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobilefx_web_on_load_failed(thread, _viewId, 0, urlString(webView), "The web content process terminated");
    }
}

@end

// WebEngine.create0 in the image calls this from any thread: the id of a new web view, whose delegate
// attaches on the main queue after the add's block. Closing the handle detaches the observers and the
// delegate before the view goes
int mobilefx_web_create(void) {
    __block int viewId = 0;
    viewId = mobile_platform_native_view_add(^UIView *{
        return [[WKWebView alloc] initWithFrame:CGRectZero configuration:[[WKWebViewConfiguration alloc] init]];
    }, ^(UIView *view) {
        [delegateOf(viewId) detach];
        [delegates removeObjectForKey:@(viewId)];
    });
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = (WKWebView *) mobile_platform_native_view_get(viewId);
        if (webView != nil) {
            if (delegates == nil) {
                delegates = [NSMutableDictionary dictionary];
            }
            delegates[@(viewId)] = [[MobilefxWebDelegate alloc] initWithId:viewId webView:webView];
        }
    });
    return viewId;
}

// WebEngine.load0 in the image calls this from any thread, a URL that does not parse fails the load
void mobilefx_web_load(int viewId, const char *url) {
    NSString *string = copyString(url);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxWebDelegate *delegate = delegateOf(viewId);
        NSURL *parsed = string == nil ? nil : [NSURL URLWithString:string];
        if (delegate == nil) {
            return;
        }
        if (parsed == nil) {
            void *thread = mobile_platform_thread();
            if (thread != NULL) {
                // started first, so the load fails as one that ran
                mobilefx_web_on_load_started(thread, viewId, utf8(string));
                mobilefx_web_on_load_failed(thread, viewId, 0, utf8(string), "Invalid URL");
            }
            return;
        }
        [delegate.webView loadRequest:[NSURLRequest requestWithURL:parsed]];
    });
}

// WebEngine.loadContent0 in the image calls this from any thread: text/html as a string, anything else as
// UTF-8 data, whose base URL may not be nil and is about:blank without one
void mobilefx_web_load_content(int viewId, const char *content, const char *mimeType, const char *baseUri) {
    NSString *contentString = copyString(content);
    NSString *mimeString = copyString(mimeType);
    NSString *baseString = copyString(baseUri);
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = delegateOf(viewId).webView;
        if (webView == nil || contentString == nil || mimeString == nil) {
            return;
        }
        NSURL *base = baseString == nil ? nil : [NSURL URLWithString:baseString];
        if ([mimeString caseInsensitiveCompare:@"text/html"] == NSOrderedSame) {
            [webView loadHTMLString:contentString baseURL:base];
        } else {
            [webView loadData:[contentString dataUsingEncoding:NSUTF8StringEncoding] MIMEType:mimeString
                    characterEncodingName:@"UTF-8" baseURL:base ?: [NSURL URLWithString:@"about:blank"]];
        }
    });
}

// WebEngine.reload0 in the image calls this from any thread
void mobilefx_web_reload(int viewId) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId).webView reload];
    });
}

// WebEngine.go0 in the image calls this from any thread, an offset without an entry does nothing
void mobilefx_web_go(int viewId, int offset) {
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = delegateOf(viewId).webView;
        WKBackForwardListItem *item = offset == 0 ? nil : [webView.backForwardList itemAtIndex:offset];
        if (item != nil) {
            [webView goToBackForwardListItem:item];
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

// WebEngine.setUserAgent0 in the image calls this from any thread, NULL for WebKit's own
void mobilefx_web_set_user_agent(int viewId, const char *ua) {
    NSString *string = copyString(ua);
    dispatch_async(dispatch_get_main_queue(), ^{
        delegateOf(viewId).webView.customUserAgent = string;
    });
}

// WebEngine.setBackground0 in the image calls this from any thread, opaque only at full alpha
void mobilefx_web_set_background(int viewId, int argb) {
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = delegateOf(viewId).webView;
        unsigned int alpha = ((unsigned int) argb >> 24) & 0xff;
        UIColor *color = [UIColor colorWithRed:((argb >> 16) & 0xff) / 255.0 green:((argb >> 8) & 0xff) / 255.0
                                          blue:(argb & 0xff) / 255.0 alpha:alpha / 255.0];
        webView.opaque = alpha == 0xff;
        webView.backgroundColor = color;
        webView.scrollView.backgroundColor = color;
        webView.underPageBackgroundColor = color;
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

// Hands the result of call to the image, json and error NULL for nil
static void scriptResult(int viewId, long long call, NSString *json, NSString *error) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobilefx_web_on_script_result(thread, viewId, call, json == nil ? NULL : json.UTF8String,
                error == nil ? NULL : utf8(error));
    }
}

// WebEngine.executeScript0 in the image calls this from any thread, and the result of call always follows
// on the main thread, an error for an unknown or closed id
void mobilefx_web_execute_script(int viewId, long long call, const char *script) {
    NSString *string = copyString(script);
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *webView = delegateOf(viewId).webView;
        if (webView == nil) {
            scriptResult(viewId, call, nil, @"no web view");
            return;
        }
        [webView evaluateJavaScript:string ?: @"" completionHandler:^(id result, NSError *error) {
            if (error != nil) {
                NSString *message = error.userInfo[@"WKJavaScriptExceptionMessage"];
                scriptResult(viewId, call, nil, [message isKindOfClass:NSString.class] ? message : error.localizedDescription);
            } else {
                scriptResult(viewId, call, jsonOf(result), nil);
            }
        }];
    });
}

// WebEngine.setFunctions0 in the image calls this from any thread: the document start script of window.app
// for the pages loaded afterwards, NULL to remove it and its channel
void mobilefx_web_set_functions(int viewId, const char *script) {
    NSString *string = copyString(script);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) setFunctions:string];
    });
}

// WebEngine.functionResult0 in the image calls this from any thread, once per call, NULL for undefined; an
// unknown or answered call does nothing
void mobilefx_web_function_result(int viewId, long long call, const char *reply) {
    NSString *string = copyString(reply);
    dispatch_async(dispatch_get_main_queue(), ^{
        [delegateOf(viewId) answer:call reply:string];
    });
}
