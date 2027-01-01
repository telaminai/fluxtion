# Factories, runtime instances and feed subscriptions

Requires JDK 21 and Maven. These three separate graphs use runtime 1.3.0, builder/compiler 1.2.0 and Maven plugin 1.3.5. Generated Java is included; ordinary builds do not require compiler sign-in. Maven still needs the declared public dependencies.

## Supply a runtime object

```sh
mvn -q clean test
mvn -q exec:java -Dexec.mainClass=com.acme.bindings.InjectionMain
```

`@Inject InstanceSupplier<LabelClient>` creates a context lookup in the graph. The host supplies its actual clients by exposed interface and optional name **before init**. Replacing a client does not itself run a business event; the next event reads the replacement. Missing required values fail during init. The host owns the clients' resources and lifetime.

## Create a node with a build-time factory

```sh
mvn -q clean test
mvn -q exec:java -Dexec.mainClass=com.acme.bindings.FactoryMain
```

`FactoryGraph` registers `PrefixFactory`; `@Config` supplies the prefix and `NodeRegistry` registers its configuration dependency. The generated processor reconstructs those nodes. It does not invoke the factory at runtime. Keep open resources and host clients in runtime injection or registered services instead.

## Manage a named-feed subscription

```sh
mvn -q clean test
mvn -q exec:java -Dexec.mainClass=com.acme.bindings.SubscriptionsMain
```

`RecordingFeed` is a synchronous single-subscriber demonstration, called on the processor owner thread. It accepts only its own feed name, the requested room and reading type. SubscriptionManager forwards named requests to registered feeds; each feed decides which to accept. Subscriptions are counted; late registration receives current subscriptions. The example deregisters an old feed before registering its replacement and tears down the processor to clean up.

The seven tests cover the displayed behaviours, a missing instance, the concrete-type/interface distinction and feed-name/topic filtering. `expected-output.txt` contains the three mains' recorded output in the order above. The mains were also run with only the application classes, runtime and Agrona on the classpath, with identical output.

## Change a graph

The default build compiles the included generated Java; it does not detect graph changes. After a graph or generation-setting change, sign in as described at https://telaminai.github.io/fluxtion/build/sign-in/ and regenerate **all three processors**:

```sh
mvn -Pregenerate clean process-classes
mvn clean test
```

Keep generated Java and GraphML together. Do not edit generated dispatch. The generation stage excludes the mains and old generated classes; the second stage compiles and tests the result. For automatic reuse checks, use https://telaminai.github.io/fluxtion/build/existing-maven/.

Guides: https://telaminai.github.io/fluxtion/run/context/, https://telaminai.github.io/fluxtion/build/factories/ and https://telaminai.github.io/fluxtion/run/subscriptions/.
