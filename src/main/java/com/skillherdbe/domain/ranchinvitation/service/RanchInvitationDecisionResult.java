package com.skillherdbe.domain.ranchinvitation.service;

public record RanchInvitationDecisionResult<T>(T response, boolean stateChanged) {
}
