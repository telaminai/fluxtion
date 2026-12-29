/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.event;

import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.node.EventHandlerNode;

/**
 * <p>
 * Event class that feeds into a Simple Event Processor(SEP) providing additional
 * meta-data about the incoming event. The additional data provided is:</p>
 *
 * <ul>
 * <li>Filtering</li>
 * <li>Event creation time</li>
 * </ul>
 *
 * <h2>Dispatch</h2>
 * A user creates an Event and publishes it to a SEP for handling via the
 * {@link DataFlow#onEvent(Object)} method.<p>
 * <p>
 * To dispatch the events within the SEP Fluxtion uses the class name to perform
 * a dispatch. When class name is used, uniqueness is guaranteed by using the
 * fully qualified class name.
 * </p>
 *
 * <h2>Filtering</h2>
 * <p>
 * An event can provide a filter field as either an int or a String, this allow
 * {@link EventHandlerNode}'s or annotated event handler methods to filter
 * the type of events they receive. The SEP will compare the filter values in
 * the {@link Event} and the handler and propagate the Event conditional upon a
 * valid match.
 *
 * <p>An event may carry both filters. Both are tried, the int filter first:
 * <ol>
 * <li>if a handler is filtered on the event's {@link #filterId()}, the
 * handlers for that id run;</li>
 * <li>otherwise, if a handler is filtered on the event's
 * {@link #filterString()}, the handlers for that string run;</li>
 * <li>otherwise only the unfiltered handlers run.</li>
 * </ol>
 * Unfiltered handlers for the event's type run in every case. So when the
 * id matches a handler the string filter is not used, and when it matches
 * none the string filter decides. This is the same in generated and
 * interpreted processors.
 *
 * @author 2024 gregory higgins.
 * @see OnEventHandler
 * @see EventHandlerNode
 */
public interface Event {
    int NO_INT_FILTER = Integer.MAX_VALUE;
    String NO_STRING_FILTER = "";

    /**
     * The integer id of a filter for this event. The event handler decides
     * whether it will filter using Strings or integer's, calling this method if
     * filtering is integer based. Integer filtering will generally be more
     * efficient than string filtering, but this depends upon the underlying
     * target platform processing characteristics.
     *
     * <p>When the event also has a {@link #filterString()}, the id is tried
     * first: if a handler is filtered on this id, the string filter is not
     * used. The handlers considered are those of every type the event is an
     * instance of. {@link #NO_INT_FILTER} means the event has no int filter.
     *
     * @return optional event filter id as integer
     */
    default int filterId() {
        return NO_INT_FILTER;
    }

    /**
     * The String id of a filter for this event. The event handler decides
     * whether it will filter using Strings or integer's, calling this method if
     * filtering is string based. Integer filtering will generally be more
     * efficient than string filtering, but this depends upon the underlying
     * target platform processing characteristics.
     *
     * <p>When the event also has a {@link #filterId()}, this string is tried
     * only if no handler is filtered on that id.
     *
     * <p>A null or empty filter matches no filtered handler: the event is
     * dispatched to the unfiltered handlers of the types it is an instance of
     * only, as an event whose filter matches no handler is.
     *
     * @return optional event filter id as String, may be null
     */
    default String filterString() {
        return NO_STRING_FILTER;
    }

    /**
     * The time the event was created. By default this is implemented with {@link System#currentTimeMillis()
     * } during construction.
     *
     * @return creation time, if less than 0 no time of creation is recorded
     */
    default long getEventTime() {
        return -1;
    }
}
