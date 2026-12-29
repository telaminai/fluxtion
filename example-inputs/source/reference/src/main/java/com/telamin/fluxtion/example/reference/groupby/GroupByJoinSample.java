/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.groupby;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.flowfunction.JoinFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Tuples;

import java.util.List;
import java.util.stream.Collectors;

// docs:start example-group-by-join-sample
public class GroupByJoinSample {

    public record Pupil(int year, String school, String name) {}

    public record School(String name) {}

    public static void main(String[] args) {
        var pupils = DataFlowBuilder.subscribe(Pupil.class).groupByToList(Pupil::school);
        var schools = DataFlowBuilder.subscribe(School.class).groupBy(School::name);

        DataFlow processor = JoinFlowBuilder.innerJoin(schools, pupils)
                .mapValues(Tuples.mapTuple(GroupByJoinSample::prettyPrint))
                .map(group -> new java.util.TreeMap<>(group.toMap()))
                .console("join:{}")
                .build();

        //register some schools
        processor.onEvent(new School("DEMO_SCHOOL_A"));
        processor.onEvent(new School("DEMO_SCHOOL_B"));

        processor.onEvent(new School("DEMO_SCHOOL_D")); // unmatched school

        //register some pupils
        processor.onEvent(new Pupil(2015, "DEMO_SCHOOL_A", "DEMO_1"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_A", "DEMO_2"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_B", "DEMO_3"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_A", "DEMO_4"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_B", "DEMO_5"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_B", "DEMO_6"));
        processor.onEvent(new Pupil(2015, "DEMO_SCHOOL_B", "DEMO_7"));
        processor.onEvent(new Pupil(2015, "DEMO_SCHOOL_C", "DEMO_8")); // unmatched pupil
    }

    private static String prettyPrint(School schoolName, List<Pupil> pupils) {
        return pupils.stream().map(Pupil::name).collect(Collectors.joining(",", "pupils[", "]"));
    }
}
// docs:end example-group-by-join-sample