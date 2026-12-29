// docs:start first-processor-alert
package com.acme.first;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
public class Alert {
    public final Risk risk;
    public Alert(@AssignToField("risk") Risk risk) { this.risk = risk; }
    @OnTrigger public boolean fire() {
        System.out.println("alert " + risk.value);
        return true;
    }
}
// docs:end first-processor-alert
