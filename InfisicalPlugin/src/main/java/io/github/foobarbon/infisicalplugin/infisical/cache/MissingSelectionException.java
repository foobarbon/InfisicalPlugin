package io.github.foobarbon.infisicalplugin.infisical.cache;

import java.io.IOException;

/**
 * No Infisical project/environment is known for a run: none is saved in the run configuration and
 * the optional .infisical.json does not provide a default either. Extends IOException so the
 * existing {@code catch (IOException | InfisicalHttpException e)} blocks keep handling it;
 * {@link io.github.foobarbon.infisicalplugin.errorMessages.ErrorNotifier} shows its message as is.
 */
public class MissingSelectionException extends IOException {

    public MissingSelectionException(String message) {
        super(message);
    }
}
