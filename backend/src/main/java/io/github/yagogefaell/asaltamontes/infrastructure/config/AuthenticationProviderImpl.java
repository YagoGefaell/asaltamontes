package io.github.yagogefaell.asaltamontes.infrastructure.config;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.service.UserService;

@Component
public class AuthenticationProviderImpl implements AuthenticationProvider {

    private final PasswordEncoder passwordEncoder;
    private final UserService userService;

    public AuthenticationProviderImpl(PasswordEncoder passwordEncoder, UserService userService) {
        this.passwordEncoder = passwordEncoder;
        this.userService = userService;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getPrincipal().toString();
        String password = authentication.getCredentials().toString();

        UserAccount user = (UserAccount) userService.loadUserByUsername(username);
        if (user.getDeletedAt() != null) {
            // A purged account is an anonymous tombstone: nobody logs in to it
            throw new BadCredentialsException("La usuaria o la contraseña no son correctas");
        }

        if (passwordEncoder.matches(password, user.getPassword())) {
            // AuthService.login answers the same neutral message as for a wrong password (T23c2)
            if (user.isSuspended()) {
                throw new LockedException("Account suspended");
            }
            return new UsernamePasswordAuthenticationToken(
                    user, password, user.getAuthorities());
        } else {
            throw new BadCredentialsException("La usuaria o la contraseña no son correctas");
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
    
}
