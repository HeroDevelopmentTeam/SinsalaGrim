package ac.grim.grimac.utils.chunks;

import ac.grim.grimac.player.GrimPlayer;
import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class GlobalChunkCache {

    public static long calculateHash(BaseChunk[] chunks, int chunkX, int chunkZ) {
        long hash = 7;
        hash = hash * 31 + chunkX;
        hash = hash * 31 + chunkZ;
        for (int i = 0; i < chunks.length; i++) {
            BaseChunk chunk = chunks[i];

            hash = hash * 31 + i;

            if (chunk == null || chunk.isEmpty())
                continue;

            for (int y = 0; y < 16; y++) {
                int yShifted = y << 4;
                for (int x = 0; x < 16; x++) {
                    int xy = x | yShifted;
                    for (int z = 0; z < 16; z++) {
                        int state = chunk.getBlockId(x, y, z);
                        if (state != 0) {
                            hash = (hash * 31 + state) * 31 + (xy | (z << 8));
                        }
                    }
                }
            }
        }
        return hash;
    }

    private static final GlobalChunkCache INSTANCE = new GlobalChunkCache();
    private final Long2ObjectMap<SharedColumn> cache = new Long2ObjectOpenHashMap<>();
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    private GlobalChunkCache() {
    }

    public static GlobalChunkCache getInstance() {
        return INSTANCE;
    }

    public SharedColumn getOrCreate(long hash, int x, int z, BaseChunk[] chunks, GrimPlayer owner) {
        lock.writeLock().lock();
        try {
            SharedColumn column = cache.get(hash);
            if (column == null) {
                if (chunks == null) return null;
                column = new SharedColumn(x, z, chunks, hash);
                cache.put(hash, column);
            }
            if (owner != null) {
                column.addOwner(owner);
            }
            return column;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void addOwner(long hash, GrimPlayer player) {
        lock.readLock().lock();
        SharedColumn column;
        try {
            column = cache.get(hash);
        } finally {
            lock.readLock().unlock();
        }

        if (column != null) {
            column.addOwner(player);
        }
    }

    public void removeOwner(long hash, GrimPlayer player) {
        lock.writeLock().lock();
        try {
            SharedColumn column = cache.get(hash);
            if (column != null) {
                column.removeOwner(player);
                if (column.hasNoOwners()) {
                    cache.remove(hash);
                }
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void removeAllOwners(GrimPlayer player) {
        lock.writeLock().lock();
        try {
            cache.values().removeIf(column -> {
                column.removeOwner(player);
                return column.hasNoOwners();
            });
        } finally {
            lock.writeLock().unlock();
        }
    }

    public static class SharedColumn {
        private final int x, z;
        private final BaseChunk[] chunks;
        private final long hash;
        private final it.unimi.dsi.fastutil.objects.Object2IntMap<GrimPlayer> owners = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<>();

        public SharedColumn(int x, int z, BaseChunk[] chunks, long hash) {
            this.x = x;
            this.z = z;
            this.chunks = chunks;
            this.hash = hash;
            owners.defaultReturnValue(0);
        }

        public int getX() {
            return x;
        }

        public int getZ() {
            return z;
        }

        public BaseChunk[] getChunks() {
            return chunks;
        }

        public long getHash() {
            return hash;
        }

        public boolean hasNoOwners() {
            return owners.isEmpty();
        }

        public void addOwner(GrimPlayer player) {
            owners.put(player, owners.getInt(player) + 1);
        }

        public void removeOwner(GrimPlayer player) {
            owners.remove(player);
        }

        public BaseChunk getChunk(int sectionY) {
            if (sectionY < 0 || sectionY >= chunks.length)
                return null;
            return chunks[sectionY];
        }
    }
}
