package com.spaceproject.utility;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.BufferUtils;

public class GPUUtil {
    private static final IntBuffer intBuffer = BufferUtils.newIntBuffer(16);

    //https://developer.download.nvidia.com/opengl/specs/GL_NVX_gpu_memory_info.txt
    public static final String GL_NVX_gpu_memory_info_ext = "GL_NVX_gpu_memory_info";
    public static final int GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX = 0x9047; // - dedicated video memory, total size (in kb) of the GPU memory
    public static final int GL_GPU_MEM_INFO_TOTAL_AVAILABLE_MEM_NVX = 0x9048; // - total available memory, total size (in Kb) of the memory available for allocations
    public static final int GL_GPU_MEM_INFO_CURRENT_AVAILABLE_MEM_NVX = 0x9049; // - current available dedicated video memory (in kb), currently unused GPU memory
    public static final int GL_GPU_MEMORY_INFO_EVICTION_COUNT_NVX = 0x904A; // - count of total evictions seen by system
    public static final int GL_GPU_MEMORY_INFO_EVICTED_MEMORY_NVX = 0x904B; // - size of total video memory evicted (in kb)

    public static int getMaxMemoryKB(){
        intBuffer.clear();
        Gdx.gl.glGetIntegerv(GL_GPU_MEM_INFO_TOTAL_AVAILABLE_MEM_NVX, intBuffer);
        return intBuffer.get();
    }

    public static int getDedicatedMemoryKB(){
        intBuffer.clear();
        Gdx.gl.glGetIntegerv(GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX, intBuffer);
        return intBuffer.get();
    }

    public static int getEvictedMemoryKB(){
        intBuffer.clear();
        Gdx.gl.glGetIntegerv(GL_GPU_MEMORY_INFO_EVICTED_MEMORY_NVX, intBuffer);
        return intBuffer.get();
    }

    //eviction counter is cumulative since driver load (system-wide, never resets), so track a baseline
    //to report only evictions that happened since the first call (roughly game startup)
    private static int evictionBaselineKB = -1;

    public static int getEvictedSinceStartKB(){
        int currentKB = getEvictedMemoryKB();
        if (evictionBaselineKB < 0)
            evictionBaselineKB = currentKB;
        return Math.max(0, currentKB - evictionBaselineKB);
    }

    public static int getAvailableMemoryKB(){
        intBuffer.clear();
        Gdx.gl.glGetIntegerv(GL_GPU_MEM_INFO_CURRENT_AVAILABLE_MEM_NVX, intBuffer);
        return intBuffer.get();
    }

    public static boolean hasMemoryInfo(){
        return Gdx.graphics.supportsExtension(GL_NVX_gpu_memory_info_ext);
    }

    //per-process VRAM usage via kernel DRM fdinfo (Linux + amdgpu): /proc/self/fdinfo/* exposes
    //"drm-memory-vram" per open /dev/dri fd. Values are duplicated across fds of the same
    //drm-client-id, so dedupe by client id. Returns -1 when unavailable (other OS/drivers).
    //This is OUR process only; there is no way to attribute other processes' VRAM without
    //root (the NVX/GL_ATI_meminfo queries above are always device-wide).
    public static long getSelfVramKB(){
        File fdinfoDir = new File("/proc/self/fdinfo");
        File[] fdinfoFiles = fdinfoDir.listFiles();
        if (fdinfoFiles == null)
            return -1;
        Map<String, Long> vramByClient = new HashMap<>();
        for (File fdinfo : fdinfoFiles) {
            try {
                String clientId = null;
                long vramKB = -1;
                boolean isDrm = false;
                for (String line : Files.readAllLines(fdinfo.toPath(), StandardCharsets.UTF_8)) {
                    if (line.startsWith("drm-driver:"))
                        isDrm = line.contains("amdgpu");
                    else if (line.startsWith("drm-client-id:"))
                        clientId = line.substring("drm-client-id:".length()).trim();
                    else if (line.startsWith("drm-memory-vram:"))
                        vramKB = Long.parseLong(line.substring("drm-memory-vram:".length()).replace("KiB", "").trim());
                }
                if (isDrm && clientId != null && vramKB >= 0)
                    vramByClient.merge(clientId, vramKB, Math::max);
            }
            catch (Exception ignore) {
                //fd vanished between listFiles and read, or not readable - skip
            }
        }
        if (vramByClient.isEmpty())
            return -1;
        long totalKB = 0;
        for (Long kb : vramByClient.values())
            totalKB += kb;
        return totalKB;
    }

    //file I/O, throttle to once per second for per-frame debug HUD use
    private static long selfVramKBCache = -1;
    private static long selfVramCacheNanos = -1;

    public static long getSelfVramKBCached(){
        long now = System.nanoTime();
        if (now - selfVramCacheNanos > 1_000_000_000L) {
            selfVramCacheNanos = now;
            selfVramKBCache = getSelfVramKB();
        }
        return selfVramKBCache;
    }

}
