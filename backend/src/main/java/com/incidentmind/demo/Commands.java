package com.incidentmind.demo;

import com.incidentmind.account.AuditService;
import com.incidentmind.account.User;
import com.incidentmind.account.UserRepository;
import com.incidentmind.calendar.Holiday;
import com.incidentmind.calendar.HolidayRepository;
import com.incidentmind.common.AppSettings;
import com.incidentmind.incident.Incident;
import com.incidentmind.incident.IncidentService;
import com.incidentmind.incident.Team;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Two tasks for the command line: java -jar incidentmind.jar --seed (demo data) and
 * --create-admin=name@company.com (password in ADMIN_PASSWORD). The program ends afterwards.
 */
@Component
public class Commands implements ApplicationRunner {

    record Entry(double ago, int by, String title, String text, int priority, Double hours, String solution,
            Integer take, String question) {}

    private static final String[] EMPLOYEES = {"Asha Rao", "Kabir Das", "Neha Patil", "Rohan Mehta", "Sara Khan", "Vikram Joshi"};

    private final UserRepository users;
    private final IncidentService service;
    private final HolidayRepository holidays;
    private final AuditService audit;
    private final PasswordEncoder passwords;
    private final AppSettings settings;
    private final ObjectMapper json;
    private final ConfigurableApplicationContext context;

    public Commands(UserRepository users, IncidentService service, HolidayRepository holidays, AuditService audit,
            PasswordEncoder passwords, AppSettings settings, ObjectMapper json, ConfigurableApplicationContext context) {
        this.users = users;
        this.service = service;
        this.holidays = holidays;
        this.audit = audit;
        this.passwords = passwords;
        this.settings = settings;
        this.json = json;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (args.containsOption("create-admin")) {
            createAdmin(args.getOptionValues("create-admin").getFirst(), System.getenv("ADMIN_PASSWORD"));
        } else if (args.containsOption("seed")) {
            System.out.println(users.count() > 0 ? "There are already users, nothing changed." : seed());
        } else {
            return;
        }
        context.close();
    }

    public void createAdmin(String email, String password) {
        if (password == null || password.length() < 10) {
            System.out.println("Set ADMIN_PASSWORD with at least 10 characters.");
            return;
        }
        User admin = users.findByEmail(email.toLowerCase()).orElseGet(() -> new User(email.toLowerCase(), "Administrator", ""));
        admin.setPasswordHash(passwords.encode(password));
        admin.setRole(User.Role.admin);
        admin.setActive(true);
        audit.add(users.save(admin), "user.admin_created", admin.getEmail(), "");
        System.out.println("Administrator " + admin.getEmail() + " is ready.");
    }

    public String seed() throws Exception {
        String password = settings.demoPassword();
        if (password == null || password.isBlank()) {
            byte[] bytes = new byte[8];
            new SecureRandom().nextBytes(bytes);
            password = HexFormat.of().formatHex(bytes);
        }
        String hash = passwords.encode(password);
        var employees = new ArrayList<User>();
        for (int i = 0; i < EMPLOYEES.length; i++) {
            employees.add(add("employee" + (i == 0 ? "" : i + 1), EMPLOYEES[i], hash, User.Role.employee, null));
        }
        var agents = List.of(
                add("agent", "Meera Iyer", hash, User.Role.agent, Team.ACCESS),
                add("agent2", "Arjun Nair", hash, User.Role.agent, Team.HARDWARE),
                add("agent3", "Divya Kulkarni", hash, User.Role.agent, Team.STORAGE));
        add("admin", "Dev Admin", hash, User.Role.admin, null);

        Entry[] entries;
        try (var file = new ClassPathResource("demo/incidents.json").getInputStream()) {
            entries = json.readValue(file, Entry[].class);
        }
        Instant now = Instant.now();
        for (Entry e : entries) {
            Instant at = now.minus(Duration.ofMinutes(Math.round(e.ago * 60)));
            User reporter = employees.get(e.by);
            Incident incident = service.report(reporter, e.title, e.text, e.priority, at);
            User agent = agents.get(e.take != null ? e.take : incident.getSuggestedTeam().ordinal() % agents.size());
            if (e.take != null || e.solution != null) {
                service.take(agent, incident.getId(), at.plus(Duration.ofMinutes(12)));
            }
            if (e.question != null) {
                service.waitForReporter(agent, incident.getId(), e.question, at.plus(Duration.ofMinutes(25)));
            }
            if (e.solution != null) {
                Instant solved = at.plus(Duration.ofMinutes(Math.round(e.hours * 60)));
                service.resolve(agent, incident.getId(), e.solution, solved);
                service.confirm(reporter, incident.getId(), true, "", solved.plus(Duration.ofMinutes(40)));
            }
        }
        addHoliday(MonthDay.of(1, 26), "Republic Day");
        addHoliday(MonthDay.of(8, 15), "Independence Day");
        addHoliday(MonthDay.of(10, 2), "Gandhi Jayanti");
        return "Demo accounts: employee@example.com, agent@example.com, admin@example.com\nPassword: " + password;
    }

    /** The next one from today */
    private void addHoliday(MonthDay date, String name) {
        LocalDate today = LocalDate.now(settings.work().zone());
        LocalDate day = date.atYear(today.getYear());
        holidays.save(new Holiday(day.isBefore(today) ? day.plusYears(1) : day, name));
    }

    private User add(String account, String name, String hash, User.Role role, Team team) {
        var user = new User(account + "@example.com", name, hash);
        user.setRole(role);
        user.setTeam(team);
        return users.save(user);
    }
}
