package io.github.yagogefaell.asaltamontes.user.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.user.domain.SupportedLocales;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;
import io.github.yagogefaell.asaltamontes.user.dto.UserUpdateDto;

@Component
public class UserProfileUpdater {

    public void applyChanges(UserAccount user, UserProfile profile, UserUpdateDto dto) {

        // USERNAME
        Optional.ofNullable(dto.username())
                .map(String::trim)
                .ifPresent(user::setUsername);

        // FULL NAME
        Optional.ofNullable(dto.fullName())
                .map(String::trim)
                .ifPresent(profile::setFullName);

        // BIO
        Optional.ofNullable(dto.bio())
                .map(String::trim)
                .ifPresent(profile::setBio);

        // CITY. Private, it is her zone (T59a): written by hand, its centre is no longer known, so «Próximas cerca de ti» uses
        // her communities until the app sends the zone again (PUT /api/users/me/zone)
        Optional.ofNullable(dto.city())
                .map(String::trim)
                .filter(city -> !city.equals(profile.getCity()))
                .ifPresent(city -> {
                    profile.setCity(city);
                    profile.setHomeLat(null);
                    profile.setHomeLng(null);
                });

        // The profile picture is linked in UserService (media ownership checks, cleanup of the old one)

        // PUBLIC PROFILE
        Optional.ofNullable(dto.isPublicProfile())
                .ifPresent(profile::setIsPublicProfile);

        // WHO CAN START A PRIVATE CHAT
        Optional.ofNullable(dto.dmPolicy())
                .ifPresent(profile::setDmPolicy);

        // INTERFACE LANGUAGE (T131a, D-084)
        Optional.ofNullable(dto.locale())
                .map(locale -> {
                    if (!SupportedLocales.isSupported(locale)) {
                        throw new BadRequestException(MessageKey.of("user.locale.unsupported"));
                    }
                    return locale;
                })
                .ifPresent(profile::setLocale);

        // The email is NOT changed here: it needs the password and the confirmation of the new address (T24b, BUG-042)

        // BIRTHDATE
        //Optional.ofNullable(dto.birthDate())
        //        .ifPresent(profile::setBirthDate);

        // PHONE NUMBER
        //Optional.ofNullable(dto.phoneNumber())
        //        .map(String::trim)
        //        .ifPresent(profile::setPhoneNumber);
    }
}
