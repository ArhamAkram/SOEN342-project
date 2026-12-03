package ats.domain;

/** Why a waiting-list entry was removed (B5). */
public enum RemovalReason {
    DECLINED,
    PATIENT_REQUEST,
    NO_LONGER_NEEDED,
    BOOKED_ELSEWHERE
}
