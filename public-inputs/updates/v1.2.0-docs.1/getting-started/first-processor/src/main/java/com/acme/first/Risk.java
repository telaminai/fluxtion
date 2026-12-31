// docs:start first-processor-risk
package com.acme.first;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
public class Risk {
    public final Price price;
    public final Position position;
    public double limit = 100;
    public transient double value;
    public Risk(@AssignToField("price") Price price, @AssignToField("position") Position position) {
        this.price = price;
        this.position = position;
    }
    @OnTrigger public boolean calc() {
        System.out.println("risk");
        value = price.last * position.pos;
        return value > limit;
    }
}
// docs:end first-processor-risk
