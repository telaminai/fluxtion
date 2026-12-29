# Service registered guide
---

Registered services allow the host application to supply implementations to the running dataflow. Nodes declare an
interest via a method annotated with @ServiceRegistered and receive the service instance (and name) when it is
registered.

## Example: registering a Cache service

Source: [ServiceRegisteredExample.java]({{ extra.fluxtion_example_src }}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/service/ServiceRegisteredExample.java)

Related interfaces: Cache, CacheImpl
- [Cache.java]({{ extra.fluxtion_example_src }}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/service/Cache.java)
- [CacheImpl.java]({{ extra.fluxtion_example_src }}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/service/CacheImpl.java)

```java
package com.telamin.fluxtion.example.reference.bindnode.service;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;

public class ServiceRegisteredExample {

    public static class MyNode {

        @ServiceRegistered
        public void cacheRegistered(Cache cache, String cacheName) {
            System.out.println("Cache registered: " + cacheName);
        }

        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("MyNode::handleStringEvent received:" + stringToProcess);
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        processor.registerService(new CacheImpl(), Cache.class, "myCache");
    }
}
```

## How it works
- A node declares a method annotated with @ServiceRegistered. Its parameters define the service type and receive the
  optional service name.
- The host registers a service instance with the processor via processor.registerService(service, InterfaceType, name).
- When the service is registered, Fluxtion invokes the annotated method, handing the instance to the node.

## Matching by type and by name

A `@ServiceRegistered` method takes the service type as its first parameter and, optionally, the service name as a
`String` second parameter. With no value it is called for every service of that type; with a value,
`@ServiceRegistered("hot")`, only for a service registered under that name. `@ServiceDeregistered` is the matching
callback for `deRegisterService`. The callbacks run when the host calls `registerService` or `deRegisterService`,
after `init()`; no event is needed.

```java
public static class Reader {
    private Cache cache;

    @ServiceRegistered
    public void cacheRegistered(Cache cache, String name) {
        System.out.println("  reader: any Cache registered, name " + name);
        this.cache = cache;
    }

    @ServiceRegistered("hot")
    public void hotRegistered(Cache cache) {
        System.out.println("  reader: Cache named hot registered");
    }

    @ServiceDeregistered
    public void cacheDeregistered(Cache cache, String name) {
        System.out.println("  reader: Cache deregistered, name " + name);
        this.cache = null;
    }

    @OnEventHandler
    public boolean onKey(String key) {
        System.out.println("  reader: " + (cache == null ? "no cache" : cache.get(key)));
        return true;
    }
}

processor.init();
processor.onEvent("a");
processor.registerService(cold, Cache.class, "cold");
processor.registerService(hot, Cache.class, "hot");
processor.onEvent("b");
processor.deRegisterService(hot, Cache.class, "hot");
processor.onEvent("c");
```

Output, the same in every processor form (example `RegisteredServices`):

```console
onEvent("a") before any service:
  reader: no cache
registerService(cold, Cache.class, "cold"):
  reader: any Cache registered, name cold
registerService(hot, Cache.class, "hot"):
  reader: Cache named hot registered
  reader: any Cache registered, name hot
onEvent("b"):
  reader: hot:b
deRegisterService(hot, Cache.class, "hot"):
  reader: Cache deregistered, name hot
onEvent("c"):
  reader: no cache
```

A callback filtered by name runs before the unfiltered callbacks of the same service. Registering a second service of
a type does not deregister the first: the node decides which one to keep.

## Sequence diagram
```mermaid
sequenceDiagram
  actor Host as Host application
  participant Proc as DataFlowProcessor
  participant Node as MyNode (consumes Cache)

  Host->>Proc: registerService(new CacheImpl(), Cache.class, "myCache")
  Proc->>Node: @ServiceRegistered cacheRegistered(cache, name)
  Node-->>Proc: ready to use cache
```

## When to use service registration
- Your dataflow needs access to host-provided infrastructure: caches, clients, feature flags, configuration, or other
  utilities.
- You want to switch implementations without changing or regenerating the graph.

## Tips
- Depend on small, well-defined interfaces (e.g., Cache) to keep nodes decoupled from concrete infrastructure.
- Use the name parameter to differentiate multiple instances of the same service type (e.g., "hot" vs. "cold" cache).
- Use `@ServiceDeregistered` to drop a service the host takes away.

## Export vs. Registered quick comparison
- Exported: graph exposes an interface to the outside; external code calls into the graph.
- Registered: host supplies an interface implementation to the graph; nodes call the service.
- Together they form a clean boundary for integrating with external systems while keeping your dataflow modular and
  testable.
