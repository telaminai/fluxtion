package com.acme.timers;

import com.telamin.fluxtion.builder.compile.config.FluxtionCompilerConfig;
import com.telamin.fluxtion.builder.compile.config.FluxtionGraphBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.ScheduledTriggerNode;

public final class TimerGraphs {
    private TimerGraphs() { }

    public static final class OneShot implements FluxtionGraphBuilder {
        public void buildGraph(EventProcessorConfig config) {
            config.addNode(new OneShotNotice(new ScheduledTriggerNode()), "notice");
            config.addEventAudit(LogLevel.INFO);
        }
        public void configureGeneration(FluxtionCompilerConfig config) {
            config.setPackageName("com.acme.timers.generated");
            config.setClassName("OneShotProcessor");
        }
    }

    public static final class Guarded implements FluxtionGraphBuilder {
        public void buildGraph(EventProcessorConfig config) {
            config.addNode(new GuardedNotice(new GenerationAlarm()), "notice");
            config.addEventAudit(LogLevel.INFO);
        }
        public void configureGeneration(FluxtionCompilerConfig config) {
            config.setPackageName("com.acme.timers.generated");
            config.setClassName("GuardedProcessor");
        }
    }
}
