// iOS natives of MobileNetwork, linked into the image

#include <sys/socket.h>

// MobileNetwork.setReceiveBufferSize in the image calls this directly, with the descriptor of the
// JDK's channel through IosSockets
int mobile_network_set_receive_buffer(int fd, int bytes) {
    int size = bytes;
    if (setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &size, sizeof(size)) != 0) {
        return -1;
    }
    int granted;
    socklen_t length = sizeof(granted);
    return getsockopt(fd, SOL_SOCKET, SO_RCVBUF, &granted, &length) == 0 ? granted : size;
}
