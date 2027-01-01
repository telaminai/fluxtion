package com.acme.hostedtimers;

import com.telamin.fluxtion.runtime.service.Service;
import com.telamin.mongoose.MongooseServer;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

public final class HostedMain {
    private HostedMain() { }

    public static void main(String[] args) throws Exception {
        try (Reader config = args.length == 0
                ? new InputStreamReader(HostedMain.class.getResourceAsStream("/timers.yml"), StandardCharsets.UTF_8)
                : Files.newBufferedReader(Path.of(args[0]))) {
            List<String> audit = new CopyOnWriteArrayList<>();
            MongooseServer server = MongooseServer.bootServer(config, record -> audit.add("---\n" + record + "\n"));
            try {
                var report = (Report) ((Service<?>) server.registeredServices().get("results")).instance();
                var settings = (ReminderSettings) ((Service<?>) server.registeredServices().get("reminderSettings")).instance();
                report.await();
                if (!report.counts().equals(Map.of("idle", 1, "guarded", 1, "finish", 1)))
                    throw new AssertionError("Unexpected timer counts: " + report.counts());
                if (!Set.copyOf(report.threads().values()).equals(Set.of("reminder-agent")))
                    throw new AssertionError("Callbacks left the owner thread: " + report.threads());
                System.out.println("YAML delay: " + settings.delayMillis() + " ms");
                System.out.println("Completed: " + report.counts());
                System.out.println("Callback threads: " + report.threads());
                System.out.println("No input feed; no scheduler service in the configuration");
            } finally { server.stop(); }
            Files.createDirectories(Path.of("target"));
            Files.writeString(Path.of("target/hosted-timers.audit.yaml"), String.join("", audit));
            System.out.println("Server stopped; audit saved to target/hosted-timers.audit.yaml");
        }
    }
}
