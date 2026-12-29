/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.inventory;

import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Nothing that ran may silently stop running. The module's earlier test executions write their reports; this check,
 * run by surefire after them, compares every test case in the reports with {@code src/test/resources/gate/test-inventory.txt}:
 * <ul>
 *   <li>{@code <class>#<case> | <status>}: a case that must run, with the status it had when listed: {@code pass},
 *   {@code skip}, {@code fail} (failing today) or {@code flaky} (pass or fail). A listed case that is missing from the
 *   reports, or whose status changed (a pass that is now skipped or failing, a skip that now passes), fails the check.</li>
 *   <li>{@code - <class>#<case> | <reason>}: a case that was taken out, and why. A case may leave the list only this
 *   way, in the same commit: the check compares the list with its version before the last commit that changed it (and
 *   with the committed version, when the file has uncommitted changes) and fails for a case that disappeared without
 *   such a line.</li>
 * </ul>
 * A case in the reports that is not in the list fails the check too, so that a new test is protected once added.
 * {@code -Dgate.recordInventory=true} rewrites the list from the reports, keeping the removal lines and writing one
 * for each case that disappeared, with no reason, for the author to give. The check is skipped when the run was
 * filtered with {@code -Dtest}.
 */
public class SuiteInventoryCheck {

    static final String LIST = "src/test/resources/gate/test-inventory.txt";
    /** The module directory: {@code GATE_MODULE} when a build runs the sources from elsewhere, else {@code basedir}. */
    private final Path module = Path.of(System.getenv("GATE_MODULE") != null ? System.getenv("GATE_MODULE")
            : System.getProperty("basedir", "."));

    @Test
    public void everyListedCaseRanWithItsStatus() throws Exception {
        String filter = System.getProperty("gate.testFilter", "");
        Assume.assumeTrue("the run was filtered with -Dtest=" + filter + "; the inventory is checked on full runs only",
                filter.isBlank() || filter.startsWith("${"));
        Map<String, String> ran = reports(Path.of(System.getProperty("basedir", ".")).resolve(
                System.getProperty("gate.reports", "target/surefire-reports")));
        Assume.assumeFalse("no test reports to check", ran.isEmpty());
        Path file = module.resolve(LIST);
        String text = Files.exists(file) ? Files.readString(file) : "";
        Inventory listed = Inventory.parse(text);
        if (Boolean.getBoolean("gate.recordInventory")) {
            Files.writeString(file, listed.recorded(ran));
            System.out.println("[inventory] " + ran.size() + " cases written to " + file);
            return;
        }
        List<String> problems = new ArrayList<>();
        listed.live.forEach((k, status) -> {
            String now = ran.get(k);
            if (now == null) problems.add("missing: " + k + " (was " + status + ")");
            else if (!status.equals(now) && !(status.equals("flaky") && !now.equals("skip"))) {
                problems.add("status changed: " + k + " was " + status + ", now " + now);
            }
        });
        ran.forEach((k, s) -> {
            if (!listed.live.containsKey(k)) problems.add("not in the list: " + k + " | " + s);
        });
        listed.removed.forEach((k, why) -> {
            if (why.isBlank()) problems.add("removed without a reason: " + k);
        });
        problems.addAll(silentRemovals(file, listed));
        System.out.println("[inventory] " + ran.size() + " cases ran; " + listed.live.size() + " listed; " + listed.removed.size()
                + " removed with a reason");
        Assert.assertTrue(problems.size() + " inventory problem(s); after a deliberate change, run with -Dgate.recordInventory=true, "
                + "give each removal its reason, and commit the list with the change:\n" + String.join("\n", problems.subList(0,
                Math.min(problems.size(), 200))), problems.isEmpty());
    }

    /** Cases that left the list between two versions of it without a removal line. */
    private List<String> silentRemovals(Path file, Inventory now) throws Exception {
        List<String> problems = new ArrayList<>();
        String rel = module.relativize(file).toString();
        String last = git("log", "-1", "--format=%H", "--", rel);
        if (last == null) {
            System.out.println("[inventory] git history not available: removals are not checked against the last commit");
            return problems;
        }
        List<String[]> pairs = new ArrayList<>();
        String head = git("show", "HEAD:./" + rel);
        if (head != null && !head.equals(Files.readString(file))) pairs.add(new String[]{"the committed list", head});
        if (!last.isBlank()) {
            String before = git("show", last.trim() + "^:./" + rel);
            if (before != null) pairs.add(new String[]{"the list before commit " + last.trim().substring(0, 10), before});
        }
        for (String[] p : pairs) {
            Inventory old = Inventory.parse(p[1]);
            for (String k : old.live.keySet()) {
                if (!now.live.containsKey(k) && !now.removed.containsKey(k)) {
                    problems.add("left the list without a removal line (compared with " + p[0] + "): " + k);
                }
            }
        }
        return problems;
    }

    private String git(String... args) throws Exception {
        List<String> cmd = new ArrayList<>(List.of("git", "-C", module.toString()));
        cmd.addAll(List.of(args));
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(false).start();
            byte[] out = p.getInputStream().readAllBytes();
            if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0) return null;
            return new String(out, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /** Every test case in a surefire report directory, keyed {@code class#case}, with pass, skip or fail. */
    static Map<String, String> reports(Path dir) throws Exception {
        Map<String, String> out = new TreeMap<>();
        if (!Files.isDirectory(dir)) return out;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.getFileName().toString().startsWith("TEST-") && p.toString().endsWith(".xml")).sorted().toList();
        }
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        for (Path p : files) {
            NodeList cases = f.newDocumentBuilder().parse(p.toFile()).getElementsByTagName("testcase");
            for (int i = 0; i < cases.getLength(); i++) {
                Element c = (Element) cases.item(i);
                String cls = c.getAttribute("classname");
                if (cls.equals(SuiteInventoryCheck.class.getName())) continue;
                String status = c.getElementsByTagName("skipped").getLength() > 0 ? "skip"
                        : c.getElementsByTagName("failure").getLength() + c.getElementsByTagName("error").getLength() > 0 ? "fail" : "pass";
                String key = cls + "#" + c.getAttribute("name");
                // a case reported twice (a rerun) keeps its worst status
                out.merge(key, status, (a, b) -> a.equals("fail") || b.equals("fail") ? "fail" : a.equals("skip") || b.equals("skip") ? "skip" : "pass");
            }
        }
        return out;
    }

    static final class Inventory {
        final Map<String, String> live = new LinkedHashMap<>();
        final Map<String, String> removed = new LinkedHashMap<>();
        final List<String> header = new ArrayList<>();

        static Inventory parse(String text) {
            Inventory inv = new Inventory();
            for (String l : text.split("\n")) {
                if (l.startsWith("#")) {
                    inv.header.add(l);
                    continue;
                }
                if (l.isBlank()) continue;
                int bar = l.lastIndexOf(" | ");
                String key = bar < 0 ? l.trim() : l.substring(0, bar).trim();
                String val = bar < 0 ? "" : l.substring(bar + 3).trim();
                if (key.startsWith("- ")) inv.removed.put(key.substring(2).trim(), val);
                else inv.live.put(key, val);
            }
            return inv;
        }

        /** The list as it would be with the reports as they are: flaky stays flaky while it passes or fails. */
        String recorded(Map<String, String> ran) {
            StringBuilder b = new StringBuilder();
            header.forEach(h -> b.append(h).append('\n'));
            ran.forEach((k, s) -> {
                String was = live.get(k);
                b.append(k).append(" | ").append("flaky".equals(was) && !s.equals("skip") ? "flaky" : s).append('\n');
            });
            Map<String, String> gone = new TreeMap<>(removed);
            live.keySet().forEach(k -> {
                if (!ran.containsKey(k)) gone.putIfAbsent(k, "");
            });
            gone.forEach((k, why) -> b.append("- ").append(k).append(" | ").append(why).append('\n'));
            return b.toString();
        }
    }
}
