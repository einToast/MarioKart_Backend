package de.fsr.mariokart_backend.user.exception;

import de.fsr.mariokart_backend.exception.EntityNotFoundException;
import lombok.experimental.StandardException;

@StandardException
public class TokenNotFoundException extends EntityNotFoundException {
}
