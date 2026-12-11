package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
@RestController
@EnableWebSecurity
@EnableMethodSecurity
public class App {
    private final Map<String, Account> accounts = new ConcurrentHashMap<>();
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final AtomicLong accountIds = new AtomicLong();
    private final AtomicLong noteIds = new AtomicLong(2);
    private final Map<Long, Note> notes = new ConcurrentHashMap<>(Map.of(
        1L, new Note(1, "user1", "user1 жеке жазбасы"),
        2L, new Note(2, "user2", "user2 жеке жазбасы")
    ));

    public App(@Value("${demo.user1-password}") String user1Password,
               @Value("${demo.user2-password}") String user2Password,
               @Value("${demo.admin-password}") String adminPassword) {
        seed("user1", "USER", user1Password);
        seed("user2", "USER", user2Password);
        seed("admin", "ADMIN", adminPassword);
    }

    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }

    private void seed(String username, String role, String password) {
        if (password.isBlank()) throw new IllegalArgumentException("Demo password must not be blank");
        accounts.put(username, new Account(accountIds.incrementAndGet(), encoder.encode(password), role));
    }

    @Bean Ownership ownership() {
        return new Ownership(notes);
    }

    public record Ownership(Map<Long, Note> notes) {
        public boolean isOwner(long id, Authentication current) {
            Note note = notes.get(id);
            return note != null && note.owner().equals(current.getName());
        }
    }

    @Bean BCryptPasswordEncoder passwordEncoder() { return encoder; }

    @Bean UserDetailsService userDetailsService() {
        return name -> {
            String username = name.toLowerCase(Locale.ROOT);
            Account account = accounts.get(username);
            if (account == null) throw new UsernameNotFoundException("Unknown account");
            return User.withUsername(username).password(account.hash()).roles(account.role()).build();
        };
    }

    @Bean SecurityFilterChain filter(HttpSecurity http, ObjectMapper json) throws Exception {
        var unauthorized = (org.springframework.security.web.AuthenticationEntryPoint) (req, res, ex) -> {
            res.setStatus(401);
            res.setContentType("application/json");
            json.writeValue(res.getOutputStream(), Map.of("status",401,"error","Unauthorized"));
        };
        return http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(c -> c.disable())
            .authorizeHttpRequests(a -> a
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/app.js", "/style.css", "/actuator/health", "/actuator/info").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                .requestMatchers("/api/admin").hasRole("ADMIN")
                .requestMatchers("/actuator/**").denyAll()
                .anyRequest().authenticated())
            .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized).accessDeniedHandler((req,res,ex) -> {
                res.setStatus(403);
                res.setContentType("application/json");
                json.writeValue(res.getOutputStream(), Map.of("status",403,"error","Forbidden"));
            }))
            .httpBasic(b -> b.authenticationEntryPoint(unauthorized)).build();
    }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    Profile register(@Valid @RequestBody Registration request) {
        String username = request.username().toLowerCase(Locale.ROOT);
        if (request.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Account account = new Account(accountIds.incrementAndGet(), encoder.encode(request.password()), "USER");
        if (accounts.putIfAbsent(username, account) != null)
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        return new Profile(account.id(), username, account.role());
    }

    @GetMapping("/api/me") Profile me(Authentication current) {
        Account account = accounts.get(current.getName());
        return new Profile(account.id(), current.getName(), account.role());
    }

    @GetMapping("/api/notes") List<NoteView> list(Authentication current) {
        return notes.values().stream().filter(n -> visible(n,current))
            .sorted(Comparator.comparingLong(Note::id)).map(n -> new NoteView(n.id(), n.text())).toList();
    }

    @GetMapping("/api/notes/summary")
    Map<String, Long> noteSummary(Authentication current) {
        long count = notes.values().stream().filter(note -> visible(note, current)).count();
        return Map.of("visibleCount", count);
    }

    @PostMapping("/api/notes")
    @ResponseStatus(HttpStatus.CREATED)
    NoteView createNote(@Valid @RequestBody NoteRequest request, Authentication current) {
        long id = noteIds.incrementAndGet();
        notes.put(id, new Note(id, current.getName(), request.text()));
        return new NoteView(id, request.text());
    }

    @GetMapping("/api/notes/{id}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isOwner(#id, authentication)")
    NoteView note(@PathVariable("id") long id) {
        Note note = notes.get(id);
        if (note == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new NoteView(note.id(), note.text());
    }

    @GetMapping("/api/admin")
    @PreAuthorize("hasRole('ADMIN')")
    Map<String, String> adminPage() { return Map.of("role", "ADMIN"); }
    private boolean visible(Note note, Authentication current) {
        return admin(current) || note.owner().equals(current.getName());
    }
    private boolean admin(Authentication current) {
        return current.getAuthorities().stream().anyMatch(role -> role.getAuthority().equals("ROLE_ADMIN"));
    }

    record Account(long id, String hash, String role) {}
    record Note(long id, String owner, String text) {}
    record NoteView(long id, String text) {}
    record Profile(long id, String username, String role) {}
    record NoteRequest(@NotBlank @Size(max=280) String text) {}
    record Registration(@NotBlank @Pattern(regexp="[a-zA-Z0-9._-]{3,32}") String username,
                        @NotBlank @Size(min=8,max=72) String password) {}
}
