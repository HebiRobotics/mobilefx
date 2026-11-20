package us.hebi.mobilefx.web;

import javafx.util.Callback;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The functions an engine offers its pages as window.app, the shim that defines them and the calls they get
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class WebFunctions {

    /** Adds the function or replaces the one of that name */
    void put(String name, Callback<Object, Object> function) {
        if (name == null || !IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException("not a JavaScript identifier: " + name);
        }
        functions.put(name, Objects.requireNonNull(function, "function"));
    }

    void remove(String name) {
        functions.remove(name);
    }

    /** The script that defines window.app at document start, null without functions */
    String script() {
        if (functions.isEmpty()) {
            return null;
        }
        var names = new StringBuilder("[");
        for (String name : functions.keySet()) {
            names.append(names.length() == 1 ? "" : ",").append(WebJson.quote(name));
        }
        names.append(']');
        return "(function(){if(window!==window.top)return;"
                + "var h=window.webkit&&webkit.messageHandlers&&webkit.messageHandlers.__mobilefx,a=window.__mobilefx,post;"
                + "if(h){post=function(m){return h.postMessage(m)}}"
                + "else if(a){var open={};a.onmessage=function(e){var r=JSON.parse(e.data),p=open[r.c];"
                + "if(p){delete open[r.c];p(e.data)}};"
                + "post=function(m,c){return new Promise(function(res){open[c]=res;a.postMessage(m)})}}"
                + "else return;"
                + "var next=0,app={};"
                + names + ".forEach(function(n){app[n]=function(arg){"
                + "if(arguments.length>1)return Promise.reject(new TypeError(n+' takes one argument'));"
                + "var c=++next,m;try{m=JSON.stringify({c:c,f:n,a:arg===undefined?null:arg})}catch(e){return Promise.reject(e)}"
                + "return post(m,c).then(function(t){var r=JSON.parse(t);if('e' in r)throw new Error(r.e);return r.v})}});"
                + "window.app=app})()";
    }

    /**
     * Runs the function of the page's request and hands the reply to the consumer, later for a CompletionStage
     *
     * @param message {"c":call,"f":name,"a":argument} with the argument absent for null
     */
    void call(String message, Consumer<String> reply) {
        String call;
        String name;
        Object argument;
        try {
            if (!(WebJson.parse(message) instanceof Map<?, ?> request)) {
                throw new IllegalArgumentException("object expected");
            }
            call = WebJson.write(request.get("c"));
            name = (String) request.get("f");
            argument = request.get("a");
        } catch (IllegalArgumentException | ClassCastException e) {
            logger.log(System.Logger.Level.WARNING, "bad function call " + message, e);
            return;
        }
        var function = functions.get(name);
        if (function == null) {
            reply.accept(error(call, "no function " + name));
            return;
        }
        Object result;
        try {
            result = function.call(argument);
        } catch (Throwable e) {
            reply.accept(error(call, messageOf(e)));
            return;
        }
        if (result instanceof CompletionStage<?> stage) {
            stage.whenComplete((value, e) -> reply.accept(e == null ? value(call, name, value) : error(call, messageOf(e))));
        } else {
            reply.accept(value(call, name, result));
        }
    }

    private static String value(String call, String name, Object value) {
        try {
            return "{\"c\":" + call + ",\"v\":" + WebJson.write(value) + "}";
        } catch (IllegalArgumentException e) {
            logger.log(System.Logger.Level.WARNING, "function " + name + " returned an " + e.getMessage());
            return error(call, e.getMessage());
        }
    }

    private static String error(String call, String message) {
        return "{\"c\":" + call + ",\"e\":" + WebJson.quote(message) + "}";
    }

    // a stage's exception comes wrapped when it failed in a dependent stage
    private static String messageOf(Throwable e) {
        if (e instanceof CompletionException && e.getCause() != null) {
            e = e.getCause();
        }
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final System.Logger logger = System.getLogger("mobilefx-web");

    // in the order they were first added
    private final Map<String, Callback<Object, Object>> functions = new LinkedHashMap<>();

}
