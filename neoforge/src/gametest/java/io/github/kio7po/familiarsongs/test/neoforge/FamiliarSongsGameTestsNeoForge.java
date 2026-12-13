package io.github.kio7po.familiarsongs.test.neoforge;

import io.github.kio7po.familiarsongs.test.BookGameTests;
import io.github.kio7po.familiarsongs.test.EffectsGameTests;
import io.github.kio7po.familiarsongs.test.LinkGameTests;
import io.github.kio7po.familiarsongs.test.LinkingGameTests;
import io.github.kio7po.familiarsongs.test.MinigameGameTests;
import io.github.kio7po.familiarsongs.test.RecipeGameTests;
import io.github.kio7po.familiarsongs.test.SummonGameTests;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/**
 * Registers the common game tests on NeoForge.
 * <p>
 * NeoForge builds a test's structure name as {@code <namespace>:<class>.<template>} unless the test carries
 * NeoForge-only annotations, which the common tests cannot use. So the tests are registered through this
 * generator instead, which uses {@link GameTest#template()} as the full structure name, as Fabric does.
 * Test names ({@code <class>.<method>}, lower case) also match Fabric's.
 */
@Mod("familiarsongs_gametest")
public final class FamiliarSongsGameTestsNeoForge {
    private static final List<Class<?>> TEST_CLASSES = List.of(SummonGameTests.class, LinkGameTests.class, MinigameGameTests.class,
            LinkingGameTests.class, BookGameTests.class, RecipeGameTests.class,
            EffectsGameTests.class);

    public FamiliarSongsGameTestsNeoForge(IEventBus modBus) {
        modBus.addListener((RegisterGameTestsEvent e) -> e.register(FamiliarSongsGameTestsNeoForge.class));
    }

    @GameTestGenerator
    public static Collection<TestFunction> commonTests() throws ReflectiveOperationException {
        List<TestFunction> tests = new ArrayList<>();
        for (Class<?> testClass : TEST_CLASSES) {
            Object instance = testClass.getDeclaredConstructor().newInstance();
            for (Method method : testClass.getDeclaredMethods()) {
                GameTest test = method.getAnnotation(GameTest.class);
                if (test != null) {
                    tests.add(toTestFunction(testClass, instance, method, test));
                }
            }
        }
        return tests;
    }

    private static TestFunction toTestFunction(Class<?> testClass, Object instance, Method method, GameTest test) {
        String name = testClass.getSimpleName().toLowerCase(Locale.ROOT) + "." + method.getName().toLowerCase(Locale.ROOT);
        Object target = Modifier.isStatic(method.getModifiers()) ? null : instance;
        return new TestFunction(
                test.batch(),
                name,
                test.template(),
                StructureUtils.getRotationForRotationSteps(test.rotationSteps()),
                test.timeoutTicks(),
                test.setupTicks(),
                test.required(),
                test.manualOnly(),
                test.requiredSuccesses(),
                test.attempts(),
                test.skyAccess(),
                helper -> invoke(method, target, helper));
    }

    /** Runs the test method, rethrowing what it threw so the test framework reports the real failure. */
    private static void invoke(Method method, Object target, GameTestHelper helper) {
        try {
            method.invoke(target, helper);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new RuntimeException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }
}
