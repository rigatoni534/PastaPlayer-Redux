// Adds a task that scores Carbonara-Sync to the PC version, without being part of the app. See README.md.
gradle.beforeProject {
    if (path == ":desktop") afterEvaluate {
        val training = rootProject.file("training")
        val main = extensions.getByType(org.gradle.api.tasks.SourceSetContainer::class.java).getByName("main")
        (main.extensions.getByName("kotlin") as org.gradle.api.file.SourceDirectorySet).srcDir(training.resolve("score"))
        tasks.register("score", org.gradle.api.tasks.JavaExec::class.java) {
            classpath = main.runtimeClasspath
            mainClass.set("com.rigatoni534.pastaplayer.lyrics.SyncBenchKt")
            systemProperty("threads", System.getenv("THREADS") ?: "4")
            // What was heard in each song, so only the first run has to listen.
            systemProperty("keep", training.resolve("keep").path)
            // SCORE_V=1 prints every line's word offsets; SCORE_ONLY limits the songs scored.
            System.getenv("SCORE_V")?.let { systemProperty("v", it) }
            System.getenv("SCORE_ONLY")?.let { systemProperty("only", it) }
            args(System.getenv("SCORE_KIND") ?: "jam", System.getenv("SCORE_DIR") ?: training.resolve("jam").path)
        }
        // Writes Carbonara-Sync's word starts on the comparison cases; see score/compare/score.py.
        tasks.register("scoreCompare", org.gradle.api.tasks.JavaExec::class.java) {
            classpath = main.runtimeClasspath
            mainClass.set("com.rigatoni534.pastaplayer.lyrics.CompareRunKt")
            systemProperty("threads", System.getenv("THREADS") ?: "4")
            systemProperty("keep", training.resolve("keep").path)
            args(System.getenv("SCORE_OUT") ?: training.resolve("compare/carbonara.tsv").path,
                training.resolve("jam").path, rootProject.file("songs").path)
        }
    }
}
