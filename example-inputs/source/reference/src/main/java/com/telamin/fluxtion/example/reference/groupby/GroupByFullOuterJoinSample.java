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

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

// docs:start example-group-by-full-outer-join-sample
public class GroupByFullOuterJoinSample {

    public record Pupil(int year, String school, String name) {}

    public record School(String name) {}

    public static void main(String[] args) {
        var schools = DataFlowBuilder.subscribe(School.class).groupBy(School::name);
        var pupils = DataFlowBuilder.subscribe(Pupil.class).groupByToList(Pupil::school);

        DataFlow processor = JoinFlowBuilder.outerJoin(schools, pupils)
                .mapValues(Tuples.mapTuple(GroupByFullOuterJoinSample::prettyPrint))
                .map(group -> new java.util.TreeMap<>(group.toMap()))
                .console("join:{}")
                .build();

        //register some schools
        processor.onEvent(new School("DEMO_SCHOOL_A"));
        processor.onEvent(new School("DEMO_SCHOOL_B"));

        //register some pupils
        processor.onEvent(new Pupil(2015, "DEMO_SCHOOL_A", "DEMO_1"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_A", "DEMO_2"));
        processor.onEvent(new Pupil(2013, "DEMO_SCHOOL_B", "DEMO_3"));

        System.out.println("full outer join\n");
        //full outer
        processor.onEvent(new Pupil(2015, "DEMO_SCHOOL_C", "DEMO_7"));
        processor.onEvent(new School("DEMO_SCHOOL_D"));
    }

    private static String prettyPrint(School schoolName, List<Pupil> pupils) {
        pupils = pupils == null ? Collections.emptyList() : pupils;
        return pupils.stream().map(Pupil::name).collect(Collectors.joining(",", "pupils[", "]"));
    }
}
// docs:end example-group-by-full-outer-join-sample