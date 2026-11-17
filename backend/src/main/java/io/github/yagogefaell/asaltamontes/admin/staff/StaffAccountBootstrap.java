package io.github.yagogefaell.asaltamontes.admin.staff;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * At startup, creates or updates the STAFF administration account from {@code STAFF_ADMIN_USERNAME} and
 * {@code STAFF_ADMIN_PASSWORD} (T45a, D-041). Both empty: does nothing. Wrong values: the exception stops the startup
 * on purpose (better not to start than to leave a weak account).
 */
@Component
@RequiredArgsConstructor
public class StaffAccountBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StaffAccountBootstrap.class);

    private final StaffAdminProperties properties;
    private final StaffAccountService service;

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            log.info("STAFF administration account not configured (STAFF_ADMIN_USERNAME and STAFF_ADMIN_PASSWORD empty)");
            return;
        }
        service.ensure(properties.getAdminUsername().trim(), properties.getAdminPassword());
    }
}
