package io.github.yagogefaell.asaltamontes.admin.staff;

/**
 * The STAFF account variables are wrong (weak password, invalid username, username of a person): the application must
 * not start. The message never contains the password.
 */
public class StaffAccountConfigurationException extends RuntimeException {

    public StaffAccountConfigurationException(String message) {
        super(message);
    }
}
