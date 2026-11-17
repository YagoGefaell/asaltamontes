package io.github.yagogefaell.asaltamontes.push.service;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;

/** Where to push: what a sender needs of a device. Never leaves the backend. */
public record PushTarget(PushChannel channel, String token, String p256dh, String auth) {

    @Override
    public String toString() {
        // The token is a capability to push to the device: keep it out of logs
        return "PushTarget[" + channel + "]";
    }
}
