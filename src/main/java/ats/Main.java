package ats;

import ats.cli.ConsoleUI;
import ats.persistence.Database;
import ats.persistence.PatientMapper;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;

/** Starts the command-line application with patient records stored in SQLite. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Path databaseFile = args.length == 0 ? Path.of("data", "clinic.sqlite") : Path.of(args[0]);
        Database database = new Database(databaseFile);
        database.initializeSchema();
        Clinic clinic = new Clinic(Clock.systemDefaultZone(), new PatientMapper(database));
        new ConsoleUI(clinic, System.in, out).run();
    }
}
