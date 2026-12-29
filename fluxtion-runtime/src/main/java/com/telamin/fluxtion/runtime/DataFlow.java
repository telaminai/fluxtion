/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.FluxtionIgnore;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.annotations.feature.Preview;
import com.telamin.fluxtion.runtime.audit.*;
import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.context.DataFlowContext;
import com.telamin.fluxtion.runtime.context.NodeDiscovery;
import com.telamin.fluxtion.runtime.describe.ProcessorDescriptor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.event.Event;
import com.telamin.fluxtion.runtime.event.Signal;
import com.telamin.fluxtion.runtime.input.EventFeed;
import com.telamin.fluxtion.runtime.input.SubscriptionManager;
import com.telamin.fluxtion.runtime.lifecycle.Lifecycle;
import com.telamin.fluxtion.runtime.node.EventHandlerNode;
import com.telamin.fluxtion.runtime.node.InstanceSupplier;
import com.telamin.fluxtion.runtime.output.SinkDeregister;
import com.telamin.fluxtion.runtime.output.SinkRegistration;
import com.telamin.fluxtion.runtime.service.Service;
import com.telamin.fluxtion.runtime.service.ServiceRegistry;
import com.telamin.fluxtion.runtime.time.ClockStrategy;

import java.util.Map;
import java.util.function.*;

/**
 * Processes events of any type and dispatches to registered {@link EventHandlerNode}
 * and methods annotated with {@link OnEventHandler}. An subclass of a DataFlow is
 * the product of running the event stream compiler on user input. On receipt of an event
 * the processor selects an execution path that comprises a set of application nodes that
 * have a reference to an incoming {@link OnEventHandler} for the specific event.
 * <p>
 * The DataFlow
 * has the following functionality:
 *
 * <ul>
 * <li>DataFlow process events of multiple type in a predictable order</li>
 * <li>Application classes are nodes managed by DataFlow and are notified in a predictable manner when an event is processed</li>
 * <li>An execution path is the set of connected nodes to a matching {@link OnEventHandler} for the incoming event</li>
 * <li>Nodes on the execution path are invoked in topological order, where object reference determine precedence</li>
 * <li>The root of the execution path is an {@link OnEventHandler}</li>
 * <li>Dispatches events based on type to the correct handler</li>
 * <li>Optional String or int filtering can be supplied to narrow the handler selection in conjunction with event type</li>
 * <li>An execution path that is unique for the Event and filter is invoked when an event is received.</li>
 * <li>All node instances are created and managed by DataFlow</li>
 * </ul>
 * starting point of event dispatch
 *
 * @author Greg Higgins
 */
public interface DataFlow extends ServiceRegistry, NodeDiscovery, Lifecycle {

    @FluxtionIgnore
    DataFlow NULL_EVENTHANDLER = e -> {
    };

    BooleanSupplier ALWAYS_FALSE = () -> false;

    /**
     * Whether anything in this processor changed during its most recent run: one value for the whole processor.
     *
     * <p>A run is one call into the processor from outside its own cycle: an event, an exported service call, a
     * buffered batch from its first {@code bufferEvent} to the {@code triggerCalculation} that ends it, a lifecycle
     * call or {@code runInEventCycle}. The value is {@code true} if, in that run, a counted call ran and returned
     * {@code true} or returns {@code void}, and {@code false} if every counted call that ran returned {@code false},
     * or none ran (a filtered miss, an unknown event type). Counted calls are event handlers that propagate,
     * {@code @OnTrigger} methods, {@link EventHandlerNode#onEvent}, the user methods an exported service calls with
     * propagation, and nested processors (their own value after the call). Work drained at the end of a run belongs to
     * that run, and a run reports over all its cycles.
     *
     * <p>Lifecycle runs and {@code runInEventCycle} report {@code true}; {@code init()} and {@code tearDown()} change
     * nothing. Before the first run and after a failed run the value is {@code true}. Read it only between runs.
     *
     * <p>The default, for processors that do not keep a change report (hand-written processors, processors generated
     * before this method existed or with the report turned off), is {@code true}: an enclosing processor then treats
     * every call as a change, which is the behaviour without a report. A hand-written processor opts in by overriding
     * this method.
     *
     * <p>The change report is an output of the processor. Code that reads it, and anything that can see whether a
     * node that depends on the processor ran, learns whether something inside the processor changed. That can depend
     * on the processor's inputs and internal state. Treat it like any other output when you decide what a processor
     * may reveal.
     *
     * @return {@code true} if the most recent run changed something, or no report is kept
     */
    default boolean changedOnLastRun() {
        return true;
    }

    /**
     * The processor's self-description (named inputs / sinks / services + a factory) — see
     * {@link ProcessorDescriptor}. Generated (AOT) processors override this with a compiler-emitted descriptor;
     * interpreted processors carry one derived from the generation model. Hand-written DataFlows inherit
     * {@code null}. Never requires {@code init()}.
     */
    default ProcessorDescriptor getDescriptor() {
        return null;
    }

    /**
     * The user can pass in a map of values to this instance. The map will be available in the graph by injecting
     * an {@link DataFlowContext}.
     *
     * <pre>
     * {@literal @}Inject
     *  public DataFlowContext context;
     *
     * </pre>
     * <p>
     * Calling this method before {@link Lifecycle#init()} will ensure all the nodes
     * see the context when their {@link Initialise} annotated methods are invoked
     */
    default void setContextParameterMap(Map<Object, Object> newContextMapping) {
        throw new UnsupportedOperationException("this DataFlow does not accept updated context map");
    }

    /**
     * inject an instance into the running instance, is available via:
     * {@link InstanceSupplier}
     * <p>
     * Can also be accessed via {@link DataFlowContext#getInjectedInstance(Class)}
     * Can also be accessed via {@link DataFlowContext#getInjectedInstanceAllowNull(Class)}
     *
     * @param instance the instance to inject
     */
    @SuppressWarnings("unckecked")
    default <T> void injectInstance(T instance) {
        injectInstance(instance, ((Class<T>) instance.getClass()));
    }

    /**
     * inject an instance into the running instance with a name qualifier, is available via:
     * {@link InstanceSupplier}. Set the qualifier of the injected with {@link Inject#instanceName()}
     * <p>
     * Can also be accessed via {@link DataFlowContext#getInjectedInstance(Class)}
     * Can also be accessed via {@link DataFlowContext#getInjectedInstanceAllowNull(Class)}
     *
     * @param instance the instance to inject
     * @param name     the qualifying name of the instance to inject
     */
    default void injectNamedInstance(Object instance, String name) {
        addContextParameter(instance.getClass().getCanonicalName() + "_" + name, instance);
    }

    /**
     * inject an instance into the running instance with a name qualifier, is available via:
     * {@link InstanceSupplier}.
     * Set the injected type supplied to the CloneableDataFlow
     * <p>
     * Can also be accessed via {@link DataFlowContext#getInjectedInstance(Class)}
     * Can also be accessed via {@link DataFlowContext#getInjectedInstanceAllowNull(Class)}
     *
     * @param instance    the instance to inject
     * @param exposedType The type to make available at the injection site
     */
    default <T, S extends T> void injectInstance(S instance, Class<T> exposedType) {
        addContextParameter(exposedType.getCanonicalName(), instance);
    }

    /**
     * inject an instance into the running instance with a name qualifier, is available via:
     * {@link InstanceSupplier}.
     * Set the name with {@link Inject#instanceName()}
     * Set the injected type supplied to the CloneableDataFlow
     * <p>
     * Can also be accessed via {@link DataFlowContext#getInjectedInstance(Class, String)}
     * Can also be accessed via {@link DataFlowContext#getInjectedInstanceAllowNull(Class, String)}
     *
     * @param instance    the instance to inject
     * @param exposedType The type to make available at the injection sit
     * @param name        the qualifying name of the instance to inject
     */
    default <T, S extends T> void injectNamedInstance(S instance, Class<T> exposedType, String name) {
        addContextParameter(exposedType.getCanonicalName() + "_" + name, instance);
    }

    default void addContextParameter(Object key, Object value) {
        throw new UnsupportedOperationException("this DataFlow does not accept updates to context map");
    }

    /**
     * Called when a new event e is ready to be processed. Calls a {@link #triggerCalculation()} first if any events
     * have been buffered.
     * <p>
     * <b>A node that throws.</b> The exception propagates to the caller unchanged (the interpreted processor may wrap
     * it, with the node's exception as the cause), and the processor stays usable:
     * every event, lifecycle and exported-service boundary clears its in-cycle flag in a {@code finally}, so the next
     * call dispatches normally. Nothing else of the failed cycle is completed: its remaining nodes and event-end methods
     * do not run, and what it queued (re-entrant events and callbacks) is discarded, never dispatched later. Handle the
     * exception where you want the cycle to go on; the processor only guarantees it is not wedged.
     * <p>
     * <b>A buffered calculation that fails first.</b> When events are buffered, this call first runs
     * {@link #triggerCalculation()}. If that calculation throws, its exception propagates from this call and {@code e} is
     * <em>not</em> dispatched. The caller cannot tell that exception from a failure of {@code e} itself, so it cannot know
     * whether resubmitting {@code e} is safe; end each buffered batch with an explicit {@link #triggerCalculation()}
     * when that distinction matters. See {@code docs/runtime/failed-event-cycles.md}.
     *
     * @param e the {@link Event Event} to process.
     */
    void onEvent(Object e);

    default void onEvent(byte value) {
        onEvent((Byte) value);
    }

    default void onEvent(char value) {
        onEvent((Character) value);
    }

    default void onEvent(short value) {
        onEvent((Short) value);
    }

    default void onEvent(int value) {
        onEvent((Integer) value);
    }

    default void onEvent(float value) {
        onEvent((Float) value);
    }

    default void onEvent(double value) {
        onEvent((Double) value);
    }

    default void onEvent(long value) {
        onEvent((Long) value);
    }

    /**
     * Buffers an event as part of a transaction only EventHandler methods are invoked, no OnTrigger methods are
     * processed. EventHandlers are marked as dirty ready for {@link #triggerCalculation()} to invoke a full event cycle
     * <p>
     * <b>A buffered handler that throws fails the whole buffered batch</b>: buffering ends, the batch's dirty state and
     * queued work are discarded, and nothing of the batch is calculated. The handlers of events buffered earlier in the
     * batch have already run and changed node state, and that is not rolled back, so resubmitting the whole batch applies
     * them twice. See {@code docs/runtime/failed-event-cycles.md}.
     *
     * @param event
     */
    default void bufferEvent(Object event) {
        throw new UnsupportedOperationException("buffering of events not supported");
    }

    default void bufferEvent(byte value) {
        bufferEvent((Byte) value);
    }

    default void bufferEvent(char value) {
        bufferEvent((Character) value);
    }

    default void bufferEvent(short value) {
        bufferEvent((Short) value);
    }

    default void bufferEvent(int value) {
        bufferEvent((Integer) value);
    }

    default void bufferEvent(float value) {
        bufferEvent((Float) value);
    }

    default void bufferEvent(double value) {
        bufferEvent((Double) value);
    }

    default void bufferEvent(long value) {
        bufferEvent((Long) value);
    }

    /**
     * Runs a graph calculation cycle invoking any {@link OnTrigger} methods whose
     * parents are marked dirty. Used in conjunction with {@link #bufferEvent(Object)}, this method marks event handlers
     * as dirty.
     */
    default void triggerCalculation() {
        throw new UnsupportedOperationException("buffering of events not supported");
    }

    default <T> void addSink(String id, Consumer<T> sink) {
        onEvent(SinkRegistration.sink(id, sink));
    }

    default void addIntSink(String id, IntConsumer sink) {
        onEvent(SinkRegistration.intSink(id, sink));
    }

    default void addDoubleSink(String id, DoubleConsumer sink) {
        onEvent(SinkRegistration.doubleSink(id, sink));
    }

    default void addLongSink(String id, LongConsumer sink) {
        onEvent(SinkRegistration.longSink(id, sink));
    }

    default void removeSink(String id) {
        onEvent(SinkDeregister.sink(id));
    }

    /**
     * Publishes an instance wrapped in a Signal and applies a class filter to the published signal
     * <p>
     * receiving an event callback in a node
     * <pre>
     * {@literal @}OnEventHandler(filterStringFromClass = Date.class)
     *  public void handleEvent(Signal<Date> date) {
     *      count++;
     *  }
     *
     * </pre>
     * <p>
     * publishing:
     * <pre>
     *     eventProcessorInstance.publishObjectSignal(new Date());
     * </pre>
     *
     * @param instance
     * @param <T>
     */
    default <T> void publishObjectSignal(T instance) {
        onEvent(new Signal<>(instance));
    }

    default <S, T> void publishObjectSignal(Class<S> filterClass, T instance) {
        onEvent(new Signal<>(filterClass, instance));
    }

    default void publishSignal(String filter) {
        publishSignal(filter, new Object());
    }

    default <T> void publishSignal(String filter, T value) {
        onEvent(new Signal<>(filter, value));
    }

    default void publishSignal(String filter, int value) {
        onEvent(Signal.intSignal(filter, value));
    }

    default void publishIntSignal(String filter, int value) {
        publishSignal(filter, value);
    }

    default void publishSignal(String filter, double value) {
        onEvent(Signal.doubleSignal(filter, value));
    }

    default void publishDoubleSignal(String filter, double value) {
        publishSignal(filter, value);
    }

    default void publishSignal(String filter, long value) {
        onEvent(Signal.longSignal(filter, value));
    }

    default void publishLongSignal(String filter, long value) {
        publishSignal(filter, value);
    }

    default <T> T getNodeById(String id) throws NoSuchFieldException {
        throw new NoSuchFieldException(id);
    }

    /**
     * Type-safe, soft-failing sibling to {@link #getNodeById(String)} —
     * returns an {@link java.util.Optional} of the node cast to the
     * requested type when both the lookup and the cast succeed, otherwise
     * empty.
     *
     * <p>Probes both lookup paths so callers don't have to know which one
     * applies: interpreter SEPs expose registered nodes through
     * {@code nodeNameLookup}, compiled SEPs route auditors through a
     * separate {@link #getAuditorById(String)} reflection lookup. The
     * dual-path workaround lives here, in one place, rather than at every
     * call site.
     *
     * <p>Replaces the typical {@code try/catch + instanceof + cast} dance.
     * Use when the caller is asking "does this node expose interface
     * {@code T}?" rather than "I know this node is registered, what's its
     * value?".
     *
     * @param id   registered node id; must not be {@code null}
     * @param type interface or class to cast to; must not be {@code null}
     * @param <T>  the requested type
     * @return the node cast to {@code T}, or empty if the id is unknown
     *         or the node does not implement {@code T}
     */
    @Preview
    default <T> java.util.Optional<T> getServiceById(String id, Class<T> type) {
        Object node = null;
        try {
            node = getNodeById(id);
        } catch (NoSuchFieldException firstMiss) {
            // Fall through to auditor probe.
        }
        if (node == null) {
            try {
                node = getAuditorById(id);
            } catch (NoSuchFieldException | IllegalAccessException secondMiss) {
                return java.util.Optional.empty();
            }
        }
        return type.isInstance(node) ? java.util.Optional.of(type.cast(node)) : java.util.Optional.empty();
    }

    /**
     * Returns this SEP's {@link com.telamin.fluxtion.runtime.service.ServiceRegistryQuery}
     * — the read-only view of {@code @ServiceRegistered} dependencies declared
     * inside the processor. Empty when the SEP has no
     * {@link com.telamin.fluxtion.runtime.service.ServiceRegistryNode}
     * (older generated SEPs or hand-built processors that opted out of the
     * standard auditor set).
     *
     * <p>Recommended over a raw node-by-id lookup — callers depend only on
     * the public query interface, not the implementation node class.
     */
    @Preview
    default java.util.Optional<com.telamin.fluxtion.runtime.service.ServiceRegistryQuery> serviceRegistryQuery() {
        return getServiceById(
                com.telamin.fluxtion.runtime.service.ServiceRegistryNode.NODE_NAME,
                com.telamin.fluxtion.runtime.service.ServiceRegistryQuery.class);
    }

    default <T> T getStreamed(String name) throws NoSuchFieldException {
        FlowFunction<T> stream = getNodeById(name);
        return stream.get();
    }

    @SuppressWarnings("unchecked")
    default <A extends Auditor> A getAuditorById(String id) throws NoSuchFieldException, IllegalAccessException {
        return getNodeById(id);
    }

    default void addEventFeed(EventFeed eventProcessorFeed) {
        throw new UnsupportedOperationException("addEventProcessorFeed not implemented");
    }

    default void removeEventFeed(EventFeed eventProcessorFeed) {
        throw new UnsupportedOperationException("removeEventProcessorFeed not implemented");
    }

    default void setAuditLogLevel(LogLevel logLevel) {
        onEvent(new EventLogControlEvent(logLevel));
    }

    default void setAuditLogLevel(LogLevel logLevel, String nodeName) {
        onEvent(new EventLogControlEvent(nodeName, null, logLevel));
    }

    default void setAuditLogProcessor(LogRecordListener logProcessor) {
        onEvent(new EventLogControlEvent(logProcessor));
    }

    default void setAuditLogRecordEncoder(LogRecord logRecord) {
        onEvent(new EventLogControlEvent(logRecord));
    }

    default void setAuditTimeFormatter(ObjLongConsumer<StringBuilder> timeFormatter) {
        onEvent(new EventLogControlEvent(timeFormatter));
    }

    /**
     * Attempts to get the last {@link LogRecord} as a String if one is available. Useful
     * for error handling if there is a filure in the graph;
     *
     * @return The last logRecord as a String if it is available
     */
    default String getLastAuditLogRecord() {
        try {
            return this.<EventLogManager>getNodeById(EventLogManager.NODE_NAME).lastRecordAsString();
        } catch (Throwable e) {
            return "";
        }
    }

    default void setClockStrategy(ClockStrategy clockStrategy) {
        onEvent(ClockStrategy.registerClockEvent(clockStrategy));
    }

    /**
     * Run {@code action} as an event cycle of this processor, with {@code auditEvent} as the cycle's audit context.
     * For a host that must run code in a processor's context which is not an event the graph handles, such as an
     * operator's command, and have it audited like one.
     *
     * <p>In a processor that implements it (generated processors, {@link DefaultEventProcessor}):
     * <ol>
     *   <li>any buffered calculation runs first, as its own cycle;</li>
     *   <li>the processor is marked as processing, so an event {@code action} raises is queued, as a re-entrant event
     *   is, and dispatched after it as its own cycle;</li>
     *   <li>every auditor is told {@code auditEvent} was received, so the clock takes the cycle's instant and the
     *   audit log opens a record naming it; node {@code auditLog} writes inside {@code action} land in that record.
     *   The clock follows the event path's contract: an {@code auditEvent} that is an {@link Event} reaches every
     *   auditor through {@code eventReceived(Event)} and supplies its own event time ({@link Event#getEventTime()});
     *   any other object reaches them through {@code eventReceived(Object)}, and the event time is the process time.
     *   The process time is a reading of the clock strategy either way;</li>
     *   <li>{@code action} runs;</li>
     *   <li>in a {@code finally}, so also when the action throws: the cycle is closed (event-end methods, the
     *   auditors' {@code processingComplete}, dirty flags reset), so its audit record is complete, the events the
     *   action queued are dispatched, and the processing mark is cleared, innermost. When {@code action} throws,
     *   what it queued is discarded, not dispatched, as for any failed cycle (see {@link #onEvent(Object)}).</li>
     * </ol>
     * A throw from a queued event, or from closing the cycle, is handled as for any event that throws: this method
     * adds no failure handling of its own beyond closing the cycle and clearing the processing mark.
     * {@code auditEvent} is NOT dispatched to any node, and nothing is marked dirty by it: an action that needs the
     * graph to react raises an event.
     *
     * <p>It is not re-entrant: called while this processor is processing (from a node), it is refused. It is not
     * thread-safe, like {@code onEvent}: the caller runs it on the thread that drives this processor. It grants no
     * capability a holder of this processor lacks: such a holder can already call {@code onEvent}, its exported
     * services and its nodes.
     *
     * <p>The default throws {@link UnsupportedOperationException}: a processor that predates this method cannot run
     * an audited cycle, and a caller that needs one must learn that, not have the action run silently outside any
     * cycle. A generated processor may also override it to throw, where the path is disabled.
     *
     * @param auditEvent what the cycle's audit record names; its {@code toString} is written to the audit log
     * @param action     the work to run in the cycle
     * @throws IllegalStateException         when called inside an event cycle of this processor
     * @throws UnsupportedOperationException from a processor that does not implement it
     */
    default void runInEventCycle(Object auditEvent, Runnable action) {
        throw new UnsupportedOperationException(
                "runInEventCycle is not supported by " + getClass().getName() + ": it predates the method");
    }

    /**
     * Returns an instance of the event processor cast to an interface type. The implemented interfaces of an event processor
     * are specified using the com.fluxtion.compiler.EventProcessorConfig#addInterfaceImplementation during the
     * building phase of the processor or using the @ExportService annotation.
     *
     * @param <T> the interface type to cast to
     * @return The {@link DataFlow} cast to an interface
     */
    @SuppressWarnings("unchecked")
    default <T> T getExportedService() {
        return (T) this;
    }

    /**
     * Determines if the event processor exports the service interface. The implemented interfaces of an event processor
     * are specified using the com.fluxtion.compiler.EventProcessorConfig#addInterfaceImplementation during the
     * building phase of the processor or using the @ExportService annotation.
     *
     * @param exportedServiceClass the type of service to search for
     * @param <T>                  the interface type to cast to
     * @return flag indicating the event processor exports the interface
     */
    default <T> boolean exportsService(Class<T> exportedServiceClass) {
        T svcExport = getExportedService();
        return exportedServiceClass.isInstance(svcExport);
    }

    /**
     * Returns an instance of the event processor cast to an interface type. The implemented interfaces of an event processor
     * are specified using the com.fluxtion.compiler.EventProcessorConfig#addInterfaceImplementation during the
     * building phase of the processor or using the @ExportService annotation.
     *
     * @param exportedServiceClass the type of service to search for
     * @param <T>                  the interface type to cast to
     * @return The {@link DataFlow} cast to an interface
     */
    default <T> T getExportedService(Class<T> exportedServiceClass) {
        return exportsService(exportedServiceClass) ? getExportedService() : null;
    }

    /**
     * Returns an instance of the event processor cast to an interface type, returning a default value if one cannot
     * be found
     *
     * @param exportedServiceClass the type of service to search for
     * @param defaultValue         default service instance to return if no service is exported
     * @param <T>                  the interface type to cast to
     * @return The {@link DataFlow} cast to an interface
     */
    default <T> T getExportedService(Class<T> exportedServiceClass, T defaultValue) {
        return exportsService(exportedServiceClass) ? getExportedService() : defaultValue;
    }

    /**
     * Passes the event processor cast to an interface for a consumer to process if the event processor exports service
     *
     * @param exportedServiceClass the type of service to search for
     * @param serviceConsumer      service consumer callback, invoked if the service is exported
     * @param <T>                  the interface type to cast to
     */
    default <T> void consumeServiceIfExported(Class<T> exportedServiceClass, Consumer<T> serviceConsumer) {
        T exportedService = getExportedService(exportedServiceClass);
        if (exportedService != null) {
            serviceConsumer.accept(exportedService);
        }
    }

    /**
     * Register a Consumer that will be called whenever an event is posted to the processor but there are no registered
     * event handlers for that type.
     *
     * @param consumer The Unknown event type handler
     * @param <T>      The type of the event
     */
    default <T> void setUnKnownEventHandler(Consumer<T> consumer) {
    }

    @Override
    default void registerService(Service<?> service) {

    }

    @Override
    default void deRegisterService(Service<?> service) {

    }

    default SubscriptionManager getSubscriptionManager() {
        throw new UnsupportedOperationException();
    }
}
