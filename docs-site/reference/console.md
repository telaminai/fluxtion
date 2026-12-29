# Console sink formatting
---

The `console(String format)` sink prints values and optional timing information to standard out. It’s handy when
learning the API and for quick visibility in tests.

Supported placeholders:

| Token | Description                                              |
|-------|----------------------------------------------------------|
| {}    | Replaced with the actual output value using `toString()` |
| %e    | Current event time                                       |
| %t    | Current wall clock time                                  |
| %p    | Current process time                                     |
| %de   | Delta between current event time and the start time     |
| %dt   | Delta between current wall clock time and the start time |
| %dp   | Delta between current process time and the start time    |

Notes on time/clock

- The times are read from the processor's clock, in milliseconds. Without a clock of your own it is the system
  clock, so `%t` and `%dt` work with no set-up.
- The start time is the wall clock time when the processor is initialised, and again when it is started.
- To control the time, for example in a test, set a clock with `setClockStrategy`. Set it after `init()`: a clock
  set before `init()` is not used. Call `start()` after setting it if the deltas should count from the new clock.
- For an event with no time of its own, `%e` and `%p` are the wall clock time when the event arrived.
- In unit tests that extend Fluxtion’s test utilities, prefer the provided methods to control time deterministically:
  `setTime(...)`, `advanceTime(...)`, `tick()`.

Recommended usage

- Prefer `{}` in documentation and tutorials for consistency.
- Use `%dt` for elapsed wall-clock examples. It is not a per-event latency measurement.

Example

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;

import java.util.concurrent.atomic.AtomicLong;

/** The time tokens of console(format), on a clock the example sets. */
public class ConsoleFormat {

    public static String upper(String s) {
        return s.toUpperCase();
    }

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(String.class)
                .map(ConsoleFormat::upper)
                .console("msg:{} | t:%t dt:%dt | e:%e de:%de | p:%p dp:%dp");
    }

    public static void run(DataFlow processor) {
        AtomicLong time = new AtomicLong(1_000);
        processor.init();
        processor.setClockStrategy(time::get);
        processor.start();
        time.set(1_250);
        processor.onEvent("a");
        time.set(1_600);
        processor.onEvent("b");
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(ConsoleFormat::graph));
    }
}
```

```console
msg:A | t:1250 dt:250 | e:1250 de:250 | p:1250 dp:250
msg:B | t:1600 dt:600 | e:1600 de:600 | p:1600 dp:600
```

The deltas count from `start()`, at clock time `1000`.
