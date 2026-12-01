package ru.abstractmenus.util.bukkit;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TestSkullsAsync {

    private Consumer<Runnable> prevAsyncRunner;
    private Consumer<Runnable> prevSyncRunner;
    private Function<String, PlayerProfile> prevAsyncProfileLoader;
    private Function<PlayerProfile, ItemStack> prevSkullBuilder;
    private Function<String, PlayerProfile> prevOnlineProfileLookup;

    private Queue<Runnable> asyncQueue;
    private Queue<Runnable> syncQueue;

    @BeforeEach
    void setUp() {
        prevAsyncRunner = Skulls.asyncRunner;
        prevSyncRunner = Skulls.syncRunner;
        prevAsyncProfileLoader = Skulls.asyncProfileLoader;
        prevSkullBuilder = Skulls.skullBuilder;
        prevOnlineProfileLookup = Skulls.onlineProfileLookup;

        asyncQueue = new ArrayDeque<>();
        syncQueue = new ArrayDeque<>();

        Skulls.clearCache();
        Skulls.asyncRunner = asyncQueue::add;
        Skulls.syncRunner = syncQueue::add;
        Skulls.onlineProfileLookup = name -> null;
    }

    @AfterEach
    void tearDown() {
        Skulls.clearCache();
        Skulls.asyncRunner = prevAsyncRunner;
        Skulls.syncRunner = prevSyncRunner;
        Skulls.asyncProfileLoader = prevAsyncProfileLoader;
        Skulls.skullBuilder = prevSkullBuilder;
        Skulls.onlineProfileLookup = prevOnlineProfileLookup;
    }

    private static PlayerProfile texturedProfile() {
        PlayerProfile profile = mock(PlayerProfile.class);
        when(profile.hasTextures()).thenReturn(true);
        return profile;
    }

    private static ItemStack mockSkull() {
        ItemStack stack = mock(ItemStack.class);
        when(stack.clone()).thenReturn(stack);
        return stack;
    }

    private void drainQueues() {
        while (!asyncQueue.isEmpty() || !syncQueue.isEmpty()) {
            while (!asyncQueue.isEmpty()) asyncQueue.poll().run();
            while (!syncQueue.isEmpty()) syncQueue.poll().run();
        }
    }

    @Test
    void cacheMissReturnsNullImmediatelyAndLoadsAsync() {
        PlayerProfile profile = texturedProfile();
        ItemStack skull = mockSkull();
        AtomicInteger fetchCount = new AtomicInteger();
        AtomicInteger callbackCount = new AtomicInteger();

        Skulls.asyncProfileLoader = name -> {
            fetchCount.incrementAndGet();
            return profile;
        };
        Skulls.skullBuilder = p -> skull;

        assertNull(Skulls.getPlayerSkull("Notch", callbackCount::incrementAndGet));
        assertEquals(1, asyncQueue.size());
        assertEquals(0, fetchCount.get());
        assertEquals(0, callbackCount.get());

        drainQueues();

        assertEquals(1, fetchCount.get());
        assertEquals(1, callbackCount.get());

        ItemStack cached = Skulls.getPlayerSkull("notch", callbackCount::incrementAndGet);
        assertSame(skull, cached);
        assertTrue(asyncQueue.isEmpty());
        assertEquals(1, callbackCount.get());
    }

    @Test
    void concurrentMissesDeduplicateFetchAndEqualCallbacks() {
        PlayerProfile profile = texturedProfile();
        ItemStack skull = mockSkull();
        AtomicInteger fetchCount = new AtomicInteger();
        AtomicInteger cbA = new AtomicInteger();
        AtomicInteger cbB = new AtomicInteger();

        record TagCallback(String id, AtomicInteger counter) implements Runnable {
            @Override
            public void run() {
                counter.incrementAndGet();
            }
        }

        Skulls.asyncProfileLoader = name -> {
            fetchCount.incrementAndGet();
            return profile;
        };
        Skulls.skullBuilder = p -> skull;

        assertNull(Skulls.getPlayerSkull("Alex", new TagCallback("same", cbA)));
        assertNull(Skulls.getPlayerSkull("alex", new TagCallback("same", cbA)));
        assertNull(Skulls.getPlayerSkull("ALEX", new TagCallback("other", cbB)));

        assertEquals(1, asyncQueue.size());

        drainQueues();

        assertEquals(1, fetchCount.get());
        assertEquals(1, cbA.get());
        assertEquals(1, cbB.get());
    }

    @Test
    void failedLookupUsesNegativeCacheUntilInvalidated() {
        AtomicInteger fetchCount = new AtomicInteger();
        AtomicInteger callbackCount = new AtomicInteger();

        Skulls.asyncProfileLoader = name -> {
            fetchCount.incrementAndGet();
            return null;
        };

        assertNull(Skulls.getPlayerSkull("GhostPlayer", callbackCount::incrementAndGet));
        drainQueues();

        assertEquals(1, fetchCount.get());
        assertEquals(0, callbackCount.get());

        assertNull(Skulls.getPlayerSkull("GhostPlayer", callbackCount::incrementAndGet));
        assertTrue(asyncQueue.isEmpty());

        Skulls.invalidatePlayerSkull("GhostPlayer");

        assertNull(Skulls.getPlayerSkull("GhostPlayer", callbackCount::incrementAndGet));
        assertEquals(1, asyncQueue.size());
    }

    @Test
    void onlinePlayerWithTexturesResolvesSynchronouslyWithoutAsyncLoad() {
        PlayerProfile online = texturedProfile();
        ItemStack skull = mockSkull();
        AtomicInteger fetchCount = new AtomicInteger();
        AtomicInteger callbackCount = new AtomicInteger();

        Skulls.onlineProfileLookup = name -> online;
        Skulls.asyncProfileLoader = name -> {
            fetchCount.incrementAndGet();
            return null;
        };
        Skulls.skullBuilder = p -> skull;

        ItemStack resolved = Skulls.getPlayerSkull("OnlineUser", callbackCount::incrementAndGet);
        assertSame(skull, resolved);
        assertTrue(asyncQueue.isEmpty());
        assertEquals(0, fetchCount.get());
        assertEquals(0, callbackCount.get());
    }
}
