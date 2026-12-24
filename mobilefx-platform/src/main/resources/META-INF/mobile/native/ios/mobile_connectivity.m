// iOS natives of MobileConnectivity, linked into the image: an NWPathMonitor on a separate queue. Its updates call
// back into the image.

#import <Foundation/Foundation.h>
#import <Network/Network.h>
#include "mobile_platform.h"

// Entry point of the image, passed by mobile_connectivity_start
typedef void (*OnState)(void *thread, int flags);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnState onState;

// The bits of MobileConnectivity.NetworkState.of
#define CONNECTED (1 << 0)
#define METERED (1 << 1)
#define CONSTRAINED (1 << 2)
#define BLOCKED (1 << 3)
#define WIFI (1 << 4)
#define CELLULAR (1 << 5)
#define ETHERNET (1 << 6)
#define OTHER (1 << 8)

// The listeners' monitor, nil while there are no listeners. MobileConnectivity calls start and stop one at a time
static nw_path_monitor_t monitor;

// A VPN is an interface of type other. Blocked when the user switched off cellular data or WiFi for the app
static int flagsOf(nw_path_t path) {
    int flags = 0;
    if (nw_path_get_status(path) == nw_path_status_satisfied) {
        flags |= CONNECTED;
    } else {
        nw_path_unsatisfied_reason_t reason = nw_path_get_unsatisfied_reason(path);
        if (reason == nw_path_unsatisfied_reason_cellular_denied || reason == nw_path_unsatisfied_reason_wifi_denied) {
            flags |= BLOCKED;
        }
    }
    if (nw_path_is_expensive(path)) {
        flags |= METERED;
    }
    if (nw_path_is_constrained(path)) {
        flags |= CONSTRAINED;
    }
    if (nw_path_uses_interface_type(path, nw_interface_type_wifi)) {
        flags |= WIFI;
    }
    if (nw_path_uses_interface_type(path, nw_interface_type_cellular)) {
        flags |= CELLULAR;
    }
    if (nw_path_uses_interface_type(path, nw_interface_type_wired)) {
        flags |= ETHERNET;
    }
    if (nw_path_uses_interface_type(path, nw_interface_type_other)) {
        flags |= OTHER;
    }
    return flags;
}

// The current path through a separate monitor and queue, which reports the path right after the monitor starts.
// Waits at most a second, and returns -1 when no path came within that second
int mobile_connectivity_state(void) {
    __block int flags = -1;
    dispatch_queue_t queue = dispatch_queue_create("mobile-connectivity-state", DISPATCH_QUEUE_SERIAL);
    dispatch_semaphore_t reported = dispatch_semaphore_create(0);
    nw_path_monitor_t once = nw_path_monitor_create();
    nw_path_monitor_set_queue(once, queue);
    nw_path_monitor_set_update_handler(once, ^(nw_path_t path) {
        flags = flagsOf(path);
        dispatch_semaphore_signal(reported);
    });
    nw_path_monitor_start(once);
    dispatch_semaphore_wait(reported, dispatch_time(DISPATCH_TIME_NOW, NSEC_PER_SEC));
    nw_path_monitor_cancel(once);
    // waits for an update that is already running on the queue
    __block int state;
    dispatch_sync(queue, ^{
        state = flags;
    });
    return state;
}

void mobile_connectivity_start(OnState stateUpcall) {
    onState = stateUpcall;
    if (monitor != nil) {
        return;
    }
    monitor = nw_path_monitor_create();
    nw_path_monitor_set_queue(monitor, dispatch_queue_create("mobile-connectivity", DISPATCH_QUEUE_SERIAL));
    nw_path_monitor_set_update_handler(monitor, ^(nw_path_t path) {
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            onState(thread, flagsOf(path));
        }
    });
    nw_path_monitor_start(monitor);
}

void mobile_connectivity_stop(void) {
    if (monitor != nil) {
        nw_path_monitor_cancel(monitor);
        monitor = nil;
    }
}
