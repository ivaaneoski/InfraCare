package com.infracare.api.incident.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.infracare.api.common.domain.DomainException;
import com.infracare.contracts.IncidentStatus;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IncidentStateMachineTest {

    private static final Map<IncidentStatus, Set<IncidentStatus>> EXPECTED_MANUAL =
            Map.of(
                    IncidentStatus.OPEN,
                    EnumSet.of(
                            IncidentStatus.ACKNOWLEDGED,
                            IncidentStatus.INVESTIGATING,
                            IncidentStatus.CLOSED),
                    IncidentStatus.ACKNOWLEDGED,
                    EnumSet.of(IncidentStatus.INVESTIGATING, IncidentStatus.CLOSED),
                    IncidentStatus.INVESTIGATING,
                    EnumSet.of(IncidentStatus.ACKNOWLEDGED, IncidentStatus.CLOSED),
                    IncidentStatus.AWAITING_APPROVAL,
                    EnumSet.noneOf(IncidentStatus.class),
                    IncidentStatus.RECOVERING,
                    EnumSet.noneOf(IncidentStatus.class),
                    IncidentStatus.RESOLVED,
                    EnumSet.of(IncidentStatus.OPEN, IncidentStatus.CLOSED),
                    IncidentStatus.CLOSED,
                    EnumSet.noneOf(IncidentStatus.class));

    @Test
    void enforcesAllManualTransitionsExhaustively() {
        for (IncidentStatus from : IncidentStatus.values()) {
            Set<IncidentStatus> allowed = EXPECTED_MANUAL.get(from);
            for (IncidentStatus to : IncidentStatus.values()) {
                if (allowed.contains(to)) {
                    assertThatCode(
                                    () ->
                                            IncidentStateMachine.validateManualTransition(
                                                    from, to, "Verified root cause fixed", null))
                            .doesNotThrowAnyException();
                } else {
                    assertThatThrownBy(
                                    () ->
                                            IncidentStateMachine.validateManualTransition(
                                                    from, to, "note", null))
                            .isInstanceOf(DomainException.class)
                            .extracting(e -> ((DomainException) e).getCode())
                            .isEqualTo("INVALID_TRANSITION");
                }
            }
        }
    }

    @Test
    void closingUnresolvedRequiresResolutionNote() {
        assertThatThrownBy(
                        () ->
                                IncidentStateMachine.validateManualTransition(
                                        IncidentStatus.OPEN, IncidentStatus.CLOSED, "   ", null))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("RESOLUTION_NOTE_REQUIRED");

        assertThatCode(
                        () ->
                                IncidentStateMachine.validateManualTransition(
                                        IncidentStatus.RESOLVED,
                                        IncidentStatus.CLOSED,
                                        null,
                                        "Existing note"))
                .doesNotThrowAnyException();
    }

    @Test
    void validatesSystemTransitions() {
        assertThatCode(
                        () ->
                                IncidentStateMachine.validateSystemTransition(
                                        IncidentStatus.AWAITING_APPROVAL,
                                        IncidentStatus.RECOVERING))
                .doesNotThrowAnyException();
        assertThatCode(
                        () ->
                                IncidentStateMachine.validateSystemTransition(
                                        IncidentStatus.RECOVERING, IncidentStatus.RESOLVED))
                .doesNotThrowAnyException();
        assertThatThrownBy(
                        () ->
                                IncidentStateMachine.validateSystemTransition(
                                        IncidentStatus.CLOSED, IncidentStatus.OPEN))
                .isInstanceOf(DomainException.class);
    }
}
