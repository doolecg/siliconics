package dev.siliconics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.siliconics.platform.Platform;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/** Asks CurseForge once a start whether this Minecraft version has a newer Siliconics. It only tells, and never downloads. */
public final class Updates {
    public static final Config.Option<Boolean> CHECK = Config.clientFlag("updates.check", true, "Ask CurseForge for a newer version when the game starts, and say so in chat when you join a world.");
    public static final Config.Option<Boolean> SERVER = Config.flag("updates.server", true, "Ask CurseForge for a newer version when a dedicated server starts, and say so in its log.");

    private static final String FILES = "https://www.curseforge.com/api/v1/mods/1888931/files?pageIndex=0&pageSize=50&sort=dateCreated&sortDescending=true&removeAlphas=true";
    private static final String PAGE = "https://www.curseforge.com/minecraft/mc-mods/siliconics/files/";
    /** The mod's version stands last in the name of its jar. */
    private static final Pattern JAR = Pattern.compile("-(\\d+(?:\\.\\d+)*)\\.jar$");
    private static final int RELEASE = 1;

    public record Update(String version, String page) {}

    private static volatile @Nullable Update found;

    private Updates() {}

    static void register() {
        Hooks.SERVER_STARTED.add(server -> { if (server.isDedicatedServer() && SERVER.get()) ask(); });
    }

    /** The newer version, once CurseForge has named one. */
    public static @Nullable Update found() { return found; }

    /** Asks on a thread of its own, so that a slow or missing connection holds nothing up. */
    public static void ask() {
        Thread asks = new Thread(() -> {
            String mine = Platform.GET.version(Siliconics.ID);
            try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
                var answer = http.send(HttpRequest.newBuilder(URI.create(FILES)).timeout(Duration.ofSeconds(15)).header("User-Agent", "Siliconics/" + mine).build(), HttpResponse.BodyHandlers.ofString());
                if (answer.statusCode() != 200) throw new java.io.IOException("status " + answer.statusCode());
                Update update = newer(answer.body(), Platform.GET.version("minecraft"), mine);
                found = update;
                if (update != null) Siliconics.LOG.warn("Siliconics {} is out, and this is {}. Get it at {}", update.version, mine, update.page);
                else Siliconics.LOG.info("Siliconics {} is up to date", mine);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                Siliconics.LOG.info("Could not ask CurseForge for a newer Siliconics: {}", e.toString());
            }
        }, "Siliconics update check");
        asks.setDaemon(true);
        asks.start();
    }

    /** The highest release in CurseForge's list of files that runs on this Minecraft version, or null if {@code mine} is as new. */
    public static @Nullable Update newer(String files, String minecraft, String mine) {
        Update best = null;
        for (JsonElement e : new JsonParser().parse(files).getAsJsonObject().getAsJsonArray("data")) {
            JsonObject file = e.getAsJsonObject();
            Matcher name = JAR.matcher(file.get("fileName").getAsString());
            if (file.get("releaseType").getAsInt() != RELEASE || !name.find()) continue;
            if (StreamSupport.stream(file.getAsJsonArray("gameVersions").spliterator(), false).noneMatch(v -> v.getAsString().equals(minecraft))) continue;
            if (compare(name.group(1), best == null ? mine : best.version) > 0) best = new Update(name.group(1), PAGE + file.get("id").getAsLong());
        }
        return best;
    }

    /** Number by number, so that 1.10 is newer than 1.9 and 1.0 is the same as 1.0.0. */
    private static int compare(String a, String b) {
        int[] x = numbers(a), y = numbers(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int by = Integer.compare(i < x.length ? x[i] : 0, i < y.length ? y[i] : 0);
            if (by != 0) return by;
        }
        return 0;
    }

    private static int[] numbers(String version) {
        return Arrays.stream(version.split("[^0-9]+")).filter(s -> !s.isEmpty()).mapToInt(Integer::parseInt).toArray();
    }
}
