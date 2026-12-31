// docs:start first-processor-price
package com.acme.first;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
public class Price {
    public transient double last;
    @OnEventHandler public boolean onTick(Tick tick) {
        System.out.println("price");
        boolean changed = tick.price() != last;
        last = tick.price();
        return changed;
    }
}
// docs:end first-processor-price
