package io.github.yagogefaell.asaltamontes.push.domain;

/** How a device is reached: the Expo push service (React Native app, T43) or the standard Web Push (PWA, T42c). */
public enum PushChannel {
    EXPO,
    WEB_PUSH
}
