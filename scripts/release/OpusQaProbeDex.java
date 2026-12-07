import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.rewriter.DexRewriter;
import com.android.tools.smali.dexlib2.rewriter.InstructionRewriter;
import com.android.tools.smali.dexlib2.rewriter.Rewriter;
import com.android.tools.smali.dexlib2.rewriter.RewriterModule;
import com.android.tools.smali.dexlib2.rewriter.Rewriters;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;

// The probe only runs on API 34. Use platform time for AndroidX test event
// timestamps so that the probe can share the target's backported Java runtime.
class OpusQaProbeDex {
    public static void main(String[] args) throws Exception {
        var original = DexFileFactory.loadDexFile(new File(args[0]), null);
        verifyUpdaterLinkage(original, new File(args[2]));
        boolean replay = args.length == 4 && args[3].equals("--wait-for-notification");
        var redirected = new AtomicBoolean();
        var rewriter = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<String> getTypeRewriter(Rewriters rewriters) {
                return type -> switch (type) {
                    case "Lj$/time/Clock;" -> "Ljava/time/Clock;";
                    case "Lj$/time/Instant;" -> "Ljava/time/Instant;";
                    default -> type;
                };
            }

            @Override
            public Rewriter<Instruction> getInstructionRewriter(Rewriters rewriters) {
                if (!replay) {
                    return super.getInstructionRewriter(rewriters);
                }
                return new InstructionRewriter(rewriters) {
                    @Override
                    public Instruction rewrite(Instruction instruction) {
                        if (instruction.getOpcode() == Opcode.INVOKE_VIRTUAL
                                && instruction instanceof Instruction35c call
                                && call.getReference() instanceof MethodReference method
                                && method.getDefiningClass().equals("Landroid/app/NotificationManager;")
                                && method.getName().equals("getActiveNotifications")
                                && method.getParameterTypes().isEmpty()) {
                            redirected.set(true);
                            var helper = new ImmutableMethodReference(
                                "Lcom/mochyy/mochymusic/core/updater/OpusQaNotification;",
                                "awaitActiveNotifications", List.of(method.getDefiningClass()), method.getReturnType()
                            );
                            return new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 1, call.getRegisterC(),
                                0, 0, 0, 0, helper);
                        }
                        return super.rewrite(instruction);
                    }
                };
            }
        });
        DexPool.writeTo(args[1], rewriter.getDexFileRewriter().rewrite(original));
        if (replay && !redirected.get()) {
            throw new IllegalStateException("The archived QA probe did not call getActiveNotifications");
        }
    }

    private static boolean updaterApi(String type) {
        return type.startsWith("Lcom/mochyy/mochymusic/core/updater/")
            || type.equals("Lcom/mochyy/mochymusic/ui/screens/update/UpdateNotificationsKt;");
    }

    private static void verifyUpdaterLinkage(DexBackedDexFile probe, File target) throws Exception {
        var probeClasses = new HashSet<String>();
        for (var cls : probe.getClasses()) {
            probeClasses.add(cls.getType());
        }
        var targetClasses = new HashSet<String>();
        var fields = new HashSet<FieldReference>();
        var methods = new HashSet<MethodReference>();
        var apk = DexFileFactory.loadDexContainer(target, null);
        for (var name : apk.getDexEntryNames()) {
            for (var cls : apk.getEntry(name).getDexFile().getClasses()) {
                if (updaterApi(cls.getType())) {
                    targetClasses.add(cls.getType());
                    cls.getFields().forEach(fields::add);
                    cls.getMethods().forEach(methods::add);
                }
            }
        }
        var missing = new TreeSet<String>();
        for (var type : probe.getTypeSection()) {
            if (updaterApi(type) && !probeClasses.contains(type) && !targetClasses.contains(type)) {
                missing.add(type);
            }
        }
        for (var field : probe.getFieldSection()) {
            var type = field.getDefiningClass();
            if (updaterApi(type) && !probeClasses.contains(type) && !fields.contains(field)) {
                missing.add(field.toString());
            }
        }
        for (var method : probe.getMethodSection()) {
            var type = method.getDefiningClass();
            if (updaterApi(type) && !probeClasses.contains(type) && !methods.contains(method)) {
                missing.add(method.toString());
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("The QA target is missing updater API:\n" + String.join("\n", missing));
        }
        System.out.println("The QA target provides the updater classes, methods and fields referenced by the probe.");
    }
}
