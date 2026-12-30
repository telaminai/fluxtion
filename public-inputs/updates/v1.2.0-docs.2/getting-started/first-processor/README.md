# A first processor of your own

Track a price and a position, calculate their risk, and alert when it exceeds 100.

```text
[Price] ────┐
            ├──→ [Risk] ──→ [Alert]
[Position] ─┘
```

## Run it

With Java 21 and Maven installed, copy this whole folder into an empty folder. It has its own POM and needs no parent project. Inside the copy:

```sh
mvn clean package
mvn exec:java -Dexec.mainClass=com.acme.first.Main
```

One test passes. The main prints:

```text
price
risk
position
risk
position
risk
alert 150.0
price
```

The inputs are price 10, trade 5, trade 10, then price 10 again. The position reaches 15, so risk reaches 150.0. The unchanged final price runs nothing further.

## The files

Java sources below are in `src/main/java/com/acme/first/`; the test is under `src/test/java/com/acme/first/`.

| File | What it does |
| --- | --- |
| [Tick.java](src/main/java/com/acme/first/Tick.java) | Carries a new price. |
| [Trade.java](src/main/java/com/acme/first/Trade.java) | Carries a change in position. |
| [Price.java](src/main/java/com/acme/first/Price.java) | Saves the price; returns false when it has not changed. |
| [Position.java](src/main/java/com/acme/first/Position.java) | Adds each trade quantity to the position. |
| [Risk.java](src/main/java/com/acme/first/Risk.java) | Multiplies price by position; returns true above the limit. |
| [Alert.java](src/main/java/com/acme/first/Alert.java) | Prints the risk when triggered. |
| [Graph.java](src/main/java/com/acme/first/Graph.java) | Connects and names the four nodes. |
| [Main.java](src/main/java/com/acme/first/Main.java) | Starts the processor, sends four inputs and closes it. |
| [RiskTest.java](src/test/java/com/acme/first/RiskTest.java) | Checks the eight output lines. |
| [pom.xml](pom.xml) | Pins dependencies and checks whether generated Java can be reused. |
| [generated/RiskProcessor.java](src/main/java/com/acme/first/generated/RiskProcessor.java) | Contains the generated calls; look at `handleEvent(Tick)` and `handleEvent(Trade)`. |

In this graph, returning true passes work to dependent nodes; returning false stops that branch. The generated source and its request stamp are included. Do not edit either by hand. The plugin recreates a source copy and picture under resources; these optional build outputs are ignored by Git.

## Change it

### 1. Change the calculation

In `Risk.calc()`, change `price.last * position.pos` to `price.last * position.pos * 2`, then run:

```sh
mvn package
```

No sign-in is needed: the processor is reused. The test fails, showing `alert 300.0` instead of `alert 150.0`. This is the test catching your changed result. Restore the calculation and run `mvn package` again; the test passes.

### 2. Change the limit

In `Risk.java`, change `public double limit = 100` to `public double limit = 200`, then run:

```sh
mvn package
```

Signed out, this stops with **FLX-1022**: the configured graph no longer matches its generated code. That is a safety net, not a broken build tool. The limit is graph configuration; event-updated fields such as `value` are transient runtime state.

### 3. Sign in once, then build twice

The risk is still 150.0, now below the limit. Remove `"alert 150.0",` from the expected list in `RiskTest`, then:

```sh
mvn fluxtion:login
mvn -DskipTests package
mvn clean package
mvn exec:java -Dexec.mainClass=com.acme.first.Main
```

If the diagnostic suggests `./mvnw`, use `mvn` here: this standalone folder uses your installed Maven. Login prints a code and browser address; approve it with your account. The first package detects the changed graph and writes the new processor **after that build has compiled**. The second compiles it and runs the updated test. The main now prints seven lines, with no alert. Do not run the first build's stale jar. No force-regeneration switch is needed.

## Good to know

- Licence: [GPL-3.0-only](https://github.com/telaminai/fluxtion-examples/blob/main/LICENSE).
- Credits: shipped/unchanged builds use zero hosted generations; the changed-limit exercise requests one generation, followed by a reuse build. Dependencies may download on a fresh machine.
