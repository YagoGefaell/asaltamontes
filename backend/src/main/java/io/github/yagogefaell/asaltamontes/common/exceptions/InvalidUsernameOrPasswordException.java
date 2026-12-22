package io.github.yagogefaell.asaltamontes.common.exceptions;

public class InvalidUsernameOrPasswordException extends RuntimeException {

    public InvalidUsernameOrPasswordException() {
        super("La usuaria o la contraseña no son correctas");
    }
    
}
