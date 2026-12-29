// docs:start first-processor-main
package com.acme.first;
import com.acme.first.generated.RiskProcessor;
public class Main {
    public static void main(String[] args) {
        var processor = new RiskProcessor();
        processor.init();
        try {
            processor.start();
            try {
                processor.onEvent(new Tick(10));
                processor.onEvent(new Trade(5));
                processor.onEvent(new Trade(10));
                processor.onEvent(new Tick(10));
            } finally { processor.stop(); }
        } finally { processor.tearDown(); }
    }
}
// docs:end first-processor-main
