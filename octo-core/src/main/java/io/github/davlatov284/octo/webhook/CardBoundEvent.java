package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.model.TokenStatus;

/** Result of a card-binding (tokenization) attempt, carrying the token on success. */
public record CardBoundEvent(TokenCallback callback) {

    /** The card token to persist. Null/meaningless when {@link #success()} is false. */
    public String cardToken() {
        return callback.cardToken();
    }

    public boolean success() {
        return callback.status() == TokenStatus.ACTIVE;
    }
}
