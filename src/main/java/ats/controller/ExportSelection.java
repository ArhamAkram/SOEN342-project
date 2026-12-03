package ats.controller;

/** What the staff member selects when exporting appointments to a calendar file. */
public enum ExportSelection {
    /** All booked appointments of one professional. Patient names are left out. */
    PROFESSIONAL,
    /** All booked appointments of one patient. */
    PATIENT,
    /** All booked appointments made under a referral of one type (the specialty referred to). */
    REFERRAL_TYPE
}
