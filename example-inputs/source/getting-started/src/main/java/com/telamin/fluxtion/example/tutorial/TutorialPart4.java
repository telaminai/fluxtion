/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */


package com.telamin.fluxtion.example.tutorial;

import com.sun.net.httpserver.HttpServer;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntAverageFlowFunction;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/** A bounded loopback-only HTTP demonstration. Port zero asks the OS for a free port. */
// docs:start example-tutorial-part4
public class TutorialPart4 {
    public record Request(int latencyMs) {}
    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? 0 : Integer.parseInt(args[0]);
        AtomicLong eventsIn = new AtomicLong(), alertsOut = new AtomicLong(), avgLatency = new AtomicLong();
        var flow = DataFlowBuilder.subscribe(Request.class).map(Request::latencyMs)
                .slidingAggregate(IntAverageFlowFunction::new, 1000, 5).sink("avgLatency")
                .filter(avg -> avg > 250).sink("alerts").build();
        flow.addSink("avgLatency", (Number average) -> avgLatency.set(average.longValue()));
        flow.addSink("alerts", ignored -> alertsOut.incrementAndGet());
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/health", exchange -> {
            byte[] body = "{\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        server.createContext("/metrics", exchange -> {
            byte[] body = ("events_in " + eventsIn.get() + "\nalerts_out " + alertsOut.get()
                    + "\navg_latency_ms " + avgLatency.get() + "\n").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain; version=0.0.4");
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        try {
            server.start();
            AtomicLong clock = new AtomicLong();
            flow.setClockStrategy(clock::get);
            for (int i = 0; i < 5; i++) {
                clock.set(i * 1000L);
                flow.onEvent(new Object());
                eventsIn.incrementAndGet();
                flow.onEvent(new Request(new int[]{100, 300, 500, 300, 300}[i]));
            }
            clock.set(5000); flow.onEvent(new Object()); // full window: 1500 / 5 = 300
            try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
                for (String endpoint : new String[]{"health", "metrics"}) {
                    var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/" + endpoint))
                            .timeout(Duration.ofSeconds(3)).GET().build();
                    var response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
                    System.out.println(response.body().stripTrailing());
                }
            }
        } finally { server.stop(0); flow.tearDown(); }
    }
}
// docs:end example-tutorial-part4
