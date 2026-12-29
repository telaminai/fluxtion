/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.annotations.AfterEvent;
import com.telamin.fluxtion.runtime.annotations.AfterTrigger;
import com.telamin.fluxtion.runtime.event.Event;
import com.telamin.fluxtion.runtime.lifecycle.Lifecycle;

/**
 * Audits runtime operations of a static event processor. An Auditor receives
 * callback notifications as the user interacts with the SEP. The auditing
 * notifications are:
 * <ul>
 * <li>node registrations during {@link Lifecycle#init() }
 * <li>receipt of events
 * <li>individual node invocations on the execution path.
 * </ul>
 * <p>
 * <p>
 * The {@link #auditInvocations() } controls the granularity of audit
 * information published to an Auditor. The boolean return has the following
 * effect:
 * <ul>
 * <li>true - auditor receives all lifecycle callbacks
 * <li>false - auditor receives all lifecycle callbacks except:
 * {@link #nodeInvoked(Object, String, String, Object) }
 * </ul>
 * <p>
 * <p>
 * An Auditor can provide various meta functions for the SEP they are registered
 * with, such as:
 * <ul>
 * <li> Generic event logger
 * <li> Node state persistence strategy
 * <li> Bespoke performance monitor
 * <li> Realtime property tracer
 * <li> Commit/rollback functionality
 * <li> A profiler
 * </ul>
 * <p>
 * <p>
 * Register an implementation of the Auditor interface with SepConfig.addAuditor
 * in the builder module, registration is a build time only operation. The
 * Fluxtion compiler automatically integrates the auditor into the generated SEP.
 *
 * @author greg higgins
 */
public interface Auditor extends Lifecycle {

    /**
     * Callback for each node registered in the SEP. This method will be invoked
     * after init, but before any event processing methods are invoked.
     *
     * @param node     The node instance in the SEP
     * @param nodeName The unique name of the node in the SEP
     */
    void nodeRegistered(Object node, String nodeName);

    /**
     * Callback indicating the Event to be processed by the SEP nodes. Will be
     * called before any node has processed the event.
     *
     * @param event the event to be processed
     */
    default void eventReceived(Event event) {
    }

    /**
     * Callback indicating the Event to be processed by the SEP nodes as an
     * Object. Will be called before any node has processed the event.
     *
     * @param event the event to be processed
     */
    default void eventReceived(Object event) {
    }

    /**
     * Callback to indicate all nodes have processed the Event and the execution
     * path for that event is complete.
     */
    default void processingComplete() {
    }

    /**
     * Callback to indicate the call into the processor failed and its cycle is being closed. It is called in place of
     * {@link #processingComplete()} at the close of a failed cycle, after the processor's failure hooks ran.
     *
     * <p>The default calls {@link #processingComplete()}, so an auditor written before this method existed is closed
     * exactly as before. It does not make such an auditor tell a failure from a success. An auditor that throws here
     * does not stop the other auditors or the rest of the close: the throwable is added to the cause as suppressed.
     *
     * @param cause the throwable that failed the call
     */
    default void processingFailed(Throwable cause) {
        processingComplete();
    }

    /**
     * Callback just before the processor starts a run of after-methods: once before the {@link AfterTrigger} methods
     * of a dispatch, once before the {@link AfterEvent} methods of a cycle, and, when a call fails, once before its
     * {@link com.telamin.fluxtion.runtime.annotations.AfterFailedEvent} methods, whether or not any of them is then
     * called. What the processor does next is on the way back from the event, not on its way through the graph.
     * A processor calls it only when its graph has such methods.
     *
     * <p>{@link EventLogManager} starts a new node entry at the next value written, so the values a node writes in
     * its after-methods never join the entry of its forward pass. The default does nothing.
     *
     * <p>Like {@link #processingComplete()} it is on the event path, so a processor calls it only on an auditor whose
     * {@link #auditEventReceipt()} is true. Processors generated for a runtime that predates it never call it.
     */
    default void unwindStarted() {
    }

    @Override
    default void init() {
    }

    @Override
    default void tearDown() {
    }

    /**
     * Callback method received by the auditor due to processing an event. This
     * method is invoked before the node in the execution path receives a
     * notification.
     *
     * @param node       The next node to process in the execution path
     * @param nodeName   The name of the node, this is the same name as the
     *                   variable name of the node in the SEP
     * @param methodName The method of the node that is next to be invoked in
     *                   the execution path.
     * @param event      The event that is the root of the of this execution path.
     */
    default void nodeInvoked(Object node, String nodeName, String methodName, Object event) {
    }

    /**
     * As {@link #nodeInvoked(Object, String, String, Object)}, also naming the annotation that made the
     * generator dispatch this callback: its simple name, for example {@code "OnTrigger"},
     * {@code "OnEventHandler"} or {@code "OnParentUpdate"}.
     *
     * <p>The generator supplies {@code annotation} as a string constant at each call site, so nothing is
     * looked up or cached at runtime. The default forwards to the four-argument form, so an auditor
     * written before this method existed sees every invocation exactly as before. Processors generated
     * before it existed call the four-argument form directly, so an auditor implementing this interface that
     * wants the annotation overrides BOTH forms, the four-argument one forwarding here with a {@code null}
     * annotation; overriding only this form receives nothing from such a processor.
     *
     * <p>A subclass of {@link EventLogManager} is the exception: there the five-argument form forwards to the
     * four-argument form, which writes the entry. Such a subclass overrides the five-argument form and calls
     * {@code super} with the same form, and never forwards its four-argument override to the five-argument
     * form: the two would call each other without end.
     *
     * @param node       The next node to process in the execution path
     * @param nodeName   The name of the node in the processor
     * @param methodName The method of the node that is next to be invoked
     * @param annotation The simple name of the dispatching annotation; {@code null} when the call arrived
     *                   through the four-argument form
     * @param event      The event that is the root of this execution path. An {@code @AfterEvent} call carries the
     *                   event its cycle was audited with, also outside an event: a lifecycle call its lifecycle
     *                   event, an exported call its audit event, a buffered calculation the last buffered event. An
     *                   {@code @AfterFailedEvent} call carries the failure's cause.
     */
    default void nodeInvoked(Object node, String nodeName, String methodName, String annotation, Object event) {
        nodeInvoked(node, nodeName, methodName, event);
    }

    /**
     * Indicates whether an auditor is interested in receiving nodeInvoked event
     * callback. Some auditors are not interested in granular monitoring of the
     * execution path and can opt out of node invocation callbacks.
     * <ul>
     * <li>true - auditor receives all lifecycle callbacks</li>
     * <li>false - auditor receives all lifecycle callbacks except:
     * nodeInvoked</li>
     * </ul>
     *
     * @return intention to receive all lifecycle callbacks.
     */
    default boolean auditInvocations() {
        return false;
    }

    /**
     * Indicates whether an auditor is interested in the per-event callbacks
     * {@link #eventReceived(Object)}, {@link #eventReceived(Event)} and
     * {@link #processingComplete()}. Some auditors exist only for their
     * {@link #nodeRegistered(Object, String)} bookkeeping and do nothing on the event path.
     * <ul>
     * <li>true - auditor receives the per-event callbacks (the default, and the behaviour
     * of every auditor written before this method existed)</li>
     * <li>false - the generated event processor does not call this auditor on the event
     * path at all</li>
     * </ul>
     * <p>
     * This is the event-path counterpart of {@link #auditInvocations()}, and it is read at
     * <b>build time</b> against the live auditor instance, exactly as that method is. Returning
     * false does not make the calls cheap — it means the generated source never contains them.
     * {@link NodeNameAuditor} returns false: it maps nodes to names during registration and
     * inherits both {@code eventReceived} no-ops, so every generated processor was paying two
     * inherited virtual calls per event for an auditor that had nothing to do.
     *
     * <p><b>If you override any of the three callbacks, this must return true.</b> The flag is read
     * from the live instance at build time and is virtual like everything else, so a subclass that
     * overrides {@code eventReceived} but inherits a {@code false} from its parent silently loses
     * its callbacks — the generated source will not contain them and nothing will report it.
     *
     * <p>The gate is deliberately coarse: it covers all three per-event callbacks together, the way
     * {@link #auditInvocations()} covers every {@code nodeInvoked} with one boolean. An auditor that
     * wants only one of them returns true and takes all three.
     *
     * @return intention to receive the per-event callbacks
     */
    default boolean auditEventReceipt() {
        return true;
    }

    /**
     * An Auditor marked with this interface will have {@link #processingComplete()}
     * called before the event nodes {@link AfterEvent}'s are processed
     * <p>
     * Normally the {@link #processingComplete()} will be called following all the nodes
     * annotated with {@link AfterEvent} have been invoked.
     */
    interface FirstAfterEvent {
    }
}
