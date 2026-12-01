package ats;

import ats.cli.ConsoleUI;
import ats.persistence.ActivityLogMapper;
import ats.persistence.AppointmentMapper;
import ats.persistence.Database;
import ats.persistence.HealthcareProfessionalMapper;
import ats.persistence.PatientMapper;
import ats.persistence.ReferralMapper;
import ats.persistence.TimeSlotMapper;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;

/** Starts the command-line application with clinic data stored in SQLite. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Path databaseFile = args.length == 0 ? Path.of("data", "clinic.sqlite") : Path.of(args[0]);
        Database database = new Database(databaseFile);
        database.initializeSchema();
        Clinic clinic = new Clinic(
                Clock.systemDefaultZone(),
                new PatientMapper(database),
                new HealthcareProfessionalMapper(database),
                new TimeSlotMapper(database),
                new ReferralMapper(database),
                new AppointmentMapper(database),
                new ActivityLogMapper(database));
        new ConsoleUI(clinic, System.in, out).run();
    }
}
