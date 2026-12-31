package com.acme.embedding;
import com.acme.embedding.generated.LifecycleProcessor;
import java.util.List;

/** This host owns the lifecycle and calls the generated processor directly. */
// docs:start embedding-generated-lifecycle
public final class EmbeddingMain {
    public static List<String> run() throws Exception {
        var processor = new LifecycleProcessor();
        LifecycleNode application = processor.getNodeById("application");
        processor.init();
        try {
            processor.start();
            try { processor.onEvent("DEMO"); }
            finally { processor.stop(); }
        } finally { processor.tearDown(); }
        return application.calls();
    }
    public static void main(String[] args) throws Exception { run(); }
}
// docs:end embedding-generated-lifecycle
