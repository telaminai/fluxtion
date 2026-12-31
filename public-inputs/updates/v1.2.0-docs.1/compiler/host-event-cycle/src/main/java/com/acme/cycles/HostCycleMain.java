package com.acme.cycles;
import com.acme.cycles.generated.CycleProcessor;
import java.util.List;

// docs:start host-event-cycle-failure
public final class HostCycleMain {
    public record Result(List<String> success, List<String> hostFailure, List<String> nodeFailure, int edits) { }
    public static Result run() throws Exception {
        var processor = new CycleProcessor();
        CycleNode work = processor.getNodeById("work");
        processor.init(); processor.start();
        try {
            work.clearTrace(); // The observation below excludes lifecycle callbacks.
            processor.runInEventCycle("success-context", () -> {
                work.edit("success");
                processor.onEvent("queued-success");
                work.note("action-ended");
            });
            List<String> success = work.trace();
            work.clearTrace();
            work.queueOnNextClose();
            var failure = new IllegalArgumentException("host failed");
            try {
                processor.runInEventCycle("failure-context", () -> {
                    work.edit("failure"); // This state change is not rolled back.
                    processor.onEvent("discard-from-action");
                    throw failure;
                });
                throw new AssertionError("the host exception must reach its caller");
            } catch (IllegalArgumentException caught) {
                if (caught != failure) throw new AssertionError("the original host exception must escape", caught);
                work.note("caught:host failed");
            }
            processor.onEvent("after-host-failure");
            List<String> hostFailure = work.trace();
            work.clearTrace();
            try {
                processor.onEvent("node-failure");
                throw new AssertionError("the node exception must reach its caller");
            } catch (IllegalStateException caught) { work.note("caught:" + caught.getMessage()); }
            processor.onEvent("after-node-failure");
            return new Result(success, hostFailure, work.trace(), work.edits());
        } finally { processor.stop(); processor.tearDown(); }
    }
    public static void main(String[] args) throws Exception {
        Result result = run();
        System.out.println("success: " + result.success());
        System.out.println("host failure: " + result.hostFailure());
        System.out.println("node failure: " + result.nodeFailure());
        System.out.println("edits retained: " + result.edits());
    }
}
// docs:end host-event-cycle-failure
