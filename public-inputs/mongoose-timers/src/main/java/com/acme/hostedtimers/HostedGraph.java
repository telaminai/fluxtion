package com.acme.hostedtimers;

import com.telamin.fluxtion.builder.compile.config.FluxtionCompilerConfig;
import com.telamin.fluxtion.builder.compile.config.FluxtionGraphBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.mongoose.service.scheduler.ScheduledTriggerNode;

public final class HostedGraph implements FluxtionGraphBuilder {
    public void buildGraph(EventProcessorConfig config) {
        var idleTimer = config.addNode(new ScheduledTriggerNode(), "idleTimer");
        var guardedTimer = config.addNode(new ReminderAlarm(), "guardedTimer");
        var finishTimer = config.addNode(new ScheduledTriggerNode(), "finishTimer");
        var idle = config.addNode(new IdleNotice(idleTimer), "idle");
        var guarded = config.addNode(new GuardedNotice(guardedTimer), "guarded");
        config.addNode(new FinishNotice(finishTimer, idle, guarded), "finish");
        config.addEventAudit(LogLevel.INFO);
    }
    public void configureGeneration(FluxtionCompilerConfig config) {
        config.setPackageName("com.acme.hostedtimers.generated");
        config.setClassName("HostedTimerProcessor");
    }
}
