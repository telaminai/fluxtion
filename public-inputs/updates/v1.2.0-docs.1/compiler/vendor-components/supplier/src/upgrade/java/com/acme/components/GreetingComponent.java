package com.acme.components;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
/** Public component API: a no-argument node with one String input. */
// docs:start supplier-component-v2
public class GreetingComponent {
    @OnEventHandler public boolean onName(String name) { System.out.println("Welcome " + name); return true; }
}
// docs:end supplier-component-v2
