/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.groupby;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

// docs:start example-group-by-map-key-sample
public class GroupByMapKeySample {

    public record Pupil(int year, String sex, String name) { }

    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder.subscribe(Pupil.class)
                .groupByFieldsAggregate(Aggregates.countFactory(), Pupil::year, Pupil::sex)
                .mapKeys(GroupByKey::getKey)//MAPS KEYS
                .map(group -> new java.util.TreeMap<>(group.toMap()))
                .console("{}")
                .build();

        processor.onEvent(new Pupil(2015, "Female", "DEMO_1"));
        processor.onEvent(new Pupil(2013, "Male", "DEMO_2"));
        processor.onEvent(new Pupil(2013, "Male", "DEMO_3"));
        processor.onEvent(new Pupil(2013, "Female", "DEMO_4"));
        processor.onEvent(new Pupil(2013, "Female", "DEMO_5"));
        processor.onEvent(new Pupil(2013, "Female", "DEMO_6"));
        processor.onEvent(new Pupil(2015, "Female", "DEMO_7"));
    }
}
// docs:end example-group-by-map-key-sample