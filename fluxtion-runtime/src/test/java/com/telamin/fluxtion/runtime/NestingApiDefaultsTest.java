/*
 * Copyright: © 2026. Gregory Higgins
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime;

import com.telamin.fluxtion.runtime.annotations.AfterFailedEvent;
import com.telamin.fluxtion.runtime.audit.Auditor;
import org.junit.Test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Defaults of the additions that let a generated processor be used as a node of another: the change report, the
 * failed-cycle auditor callback and the failure hook annotation.
 */
public class NestingApiDefaultsTest {

    @Test
    public void aDataFlowReportsAChangeByDefault() {
        DataFlow handWritten = e -> {
        };
        assertTrue(handWritten.changedOnLastRun());
        assertTrue(DataFlow.NULL_EVENTHANDLER.changedOnLastRun());
    }

    @Test
    public void processingFailedDefaultsToProcessingComplete() {
        List<String> calls = new ArrayList<>();
        Auditor auditor = new Auditor() {
            @Override
            public void nodeRegistered(Object node, String nodeName) {
            }

            @Override
            public void processingComplete() {
                calls.add("complete");
            }
        };
        auditor.processingFailed(new IllegalStateException("failed"));
        assertEquals(List.of("complete"), calls);
    }

    @Test
    public void afterFailedEventIsARuntimeMethodAnnotationWithoutAttributes() throws Exception {
        assertTrue(AfterFailedEvent.class.isAnnotation());
        assertEquals(RetentionPolicy.RUNTIME, AfterFailedEvent.class.getAnnotation(Retention.class).value());
        assertArrayEquals(new ElementType[]{ElementType.METHOD}, AfterFailedEvent.class.getAnnotation(Target.class).value());
        assertEquals(0, AfterFailedEvent.class.getDeclaredMethods().length);
        assertEquals(AfterFailedEvent.class,
                Hooked.class.getMethod("clean").getAnnotation(AfterFailedEvent.class).annotationType());
    }

    public static class Hooked {
        @AfterFailedEvent
        public void clean() {
        }
    }
}
