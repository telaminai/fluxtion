/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.frontpage.multijoin;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.example.frontpage.multijoin.userfunc.*;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleAverageFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.time.FixedRateTrigger;

import java.util.concurrent.atomic.AtomicLong;


/** Joins profiles, contacts and current/windowed readings; emits alarm transitions only. */
// docs:start example-multi-feed-join-example
public class MultiFeedJoinExample {

    public static void main(String[] args) {
        //build realtime machine monitor
        var currentMachineTemp = DataFlowBuilder.groupBy(
                MachineReadingEvent::id, MachineReadingEvent::temp);

        //create a stream of averaged machine sliding temps,
        //with a 4-second window and 1 second buckets grouped by machine id
        var avgMachineTemp = DataFlowBuilder.subscribe(MachineReadingEvent.class)
                .groupBySliding(
                        MachineReadingEvent::id,
                        MachineReadingEvent::temp,
                        DoubleAverageFlowFunction::new,
                        1000,
                        4);

        //join machine profiles with contacts and then with readings.
        //Publish alarms with stateful user function
        var tempMonitor = DataFlowBuilder.groupBy(MachineProfileEvent::id)
                .mapValues(MachineState::new)
                .mapBi(
                        DataFlowBuilder.groupBy(SupportContactEvent::locationCode),
                        Helpers::addContact)
                .innerJoin(currentMachineTemp, MachineState::setCurrentTemperature)
                .innerJoin(avgMachineTemp, MachineState::setAvgTemperature)
                .publishTriggerOverride(FixedRateTrigger.atMillis(1_000))
                .filterValues(MachineState::outsideOperatingTemp)
                .map(GroupBy::toMap)
                .map(new AlarmDeltaFilter()::updateActiveAlarms)
                .filter(AlarmDeltaFilter::isChanged)
                .sink("alarmPublisher")
                .build();

        runSimulation(tempMonitor);
    }

    private static void runSimulation(DataFlow tempMonitor) {
        tempMonitor.addSink("alarmPublisher", Helpers::prettyPrintAlarms);

        AtomicLong clock = new AtomicLong();
        tempMonitor.setClockStrategy(clock::get);
        tempMonitor.onEvent(new MachineProfileEvent("DEMO_MACHINE", LocationCode.USA_EAST_1, 70, 60));
        tempMonitor.onEvent(new SupportContactEvent("DEMO_SUPPORT", LocationCode.USA_EAST_1, "DEMO contact"));
        // The first full window averages 80, then five cool readings clear both limits.
        for (int i = 0; i < 9; i++) {
            clock.set(i * 1000L);
            tempMonitor.onEvent(new Object());
            tempMonitor.onEvent(new MachineReadingEvent("DEMO_MACHINE", i < 4 ? 80 : 20));
        }
        clock.set(9000);
        tempMonitor.onEvent(new Object());
        tempMonitor.tearDown();
    }
}
// docs:end example-multi-feed-join-example
