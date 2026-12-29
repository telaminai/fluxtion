# Configure application logging

<p class="lead">Keep application messages and structured event-audit records as distinct outputs.</p>

Ordinary framework messages can use Java Util Logging. The default event-audit sink writes to `System.out`, and changing a level with `setAuditLogLevel` also prints a configuration message there; a JUL bridge does not redirect either one. Install an audit sink explicitly when its destination matters. The published `LogConfigDemoRunner` demonstrates bridging JUL to Log4j2 and using a selected configuration file. Its versioned source and run command are in the [examples catalogue](../test/examples.md).

## Configure before classes initialise

When using the Log4j2 JUL bridge, provide its library and select its manager at JVM startup:

```text
-Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager
-Dlog4j.configurationFile=log4j2.yaml
```

An explicit configuration path avoids relying on default discovery. Keep Log4j2 bridge/API/core versions compatible, and include a YAML parser if choosing YAML configuration. Use your application's dependency policy rather than copying the older guide's library versions as a current recommendation.

Check the loaded configuration, effective levels and output destination with a known application message and a known JUL message. The actual appender configuration decides the file path; the old guide names two different locations for its example, so do not infer one from the prose.

## Keep audit framing intact

A logging appender can carry audit output, but adding timestamp prefixes or merging records without separators can break the record container. Follow [audit authoring](audit.md) for the structured sink and format. Turning DEBUG on for a package does not by itself enable graph invocation tracing or create missing audit fields.

For a hosted application use its launcher/configuration and [Mongoose's guidance](../run/mongoose.md). Avoid sending secrets or full sensitive objects to either output.
