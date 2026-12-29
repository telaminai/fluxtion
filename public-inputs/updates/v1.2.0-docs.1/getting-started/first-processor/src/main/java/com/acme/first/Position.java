// docs:start first-processor-position
package com.acme.first;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
public class Position {
    public transient int pos;
    @OnEventHandler public boolean onTrade(Trade trade) {
        System.out.println("position");
        pos += trade.qty();
        return trade.qty() != 0;
    }
}
// docs:end first-processor-position
