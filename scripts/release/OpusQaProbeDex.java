import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.rewriter.DexRewriter;
import com.android.tools.smali.dexlib2.rewriter.Rewriter;
import com.android.tools.smali.dexlib2.rewriter.RewriterModule;
import com.android.tools.smali.dexlib2.rewriter.Rewriters;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.io.File;

// The probe only runs on API 34. Use platform time for AndroidX test event
// timestamps so that the probe can share the target's backported Java runtime.
class OpusQaProbeDex {
    public static void main(String[] args) throws Exception {
        var original = DexFileFactory.loadDexFile(new File(args[0]), null);
        var rewriter = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<String> getTypeRewriter(Rewriters rewriters) {
                return type -> switch (type) {
                    case "Lj$/time/Clock;" -> "Ljava/time/Clock;";
                    case "Lj$/time/Instant;" -> "Ljava/time/Instant;";
                    default -> type;
                };
            }
        });
        DexPool.writeTo(args[1], rewriter.getDexFileRewriter().rewrite(original));
    }
}
