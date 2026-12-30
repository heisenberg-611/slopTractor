import com.sloptractor.aifeed.logic.CaptionClassifier
import com.sloptractor.aifeed.logic.DatabaseFile
import com.sloptractor.aifeed.logic.DatabaseNames
import com.sloptractor.aifeed.logic.DetectionData
import com.sloptractor.aifeed.logic.ExampleBook
import com.sloptractor.aifeed.logic.LearningExample
import com.sloptractor.aifeed.logic.ModelReport
import com.sloptractor.aifeed.logic.ModelTrainer
import com.sloptractor.aifeed.logic.TrainingResult
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.system.exitProcess

private val KEY_FILE = File("database-signing.key")
private val SOURCE_FILE = File("database/source.txt")
private val DATABASE_FILE = File("database/sloptractor.db")
private val TRAINING_DIR = File("training")
private val APP_KEY_FILE = File("app/src/main/java/com/sloptractor/aifeed/update/DetectionDatabase.kt")

fun main(args: Array<String>) {
    when (args.singleOrNull()) {
        "keygen" -> generateKey()
        "evaluate" -> println(ModelReport.create(readExamples().all, base = null).format())
        "build" -> buildDatabase(withModel = true)
        "build-without-model" -> buildDatabase(withModel = false)
        else -> fail("Usage: ./gradlew -q :database-tool:run --args=\"keygen|evaluate|build|build-without-model\"")
    }
}

private fun generateKey() {
    if (KEY_FILE.exists()) fail("$KEY_FILE already exists. Apps only accept updates signed with it.")
    val pair = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }
    val ownerOnly = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))
    Files.createFile(KEY_FILE.toPath(), ownerOnly)
    KEY_FILE.writeText(Base64.getEncoder().encodeToString(pair.private.encoded))
    println(Base64.getEncoder().encodeToString(pair.public.encoded))
}

/** Without [withModel], the shared caption model is withdrawn from every app. */
private fun buildDatabase(withModel: Boolean) {
    if (!KEY_FILE.exists()) fail("$KEY_FILE is missing. Restore it from your backup.")
    val publicKey = appPublicKey()
    val published = if (DATABASE_FILE.exists()) {
        DatabaseFile.open(DATABASE_FILE.readBytes(), publicKey) ?: fail("$DATABASE_FILE is damaged")
    } else {
        null
    }
    val version = (published?.version ?: 0) + 1
    // The version comes from the published file, so that it can never be forgotten.
    val source = DatabaseFile.parse("format\t1\nversion\t$version\n" + SOURCE_FILE.readText())
        ?: fail("$SOURCE_FILE has a missing or invalid entry")

    val data = DetectionData(
        version = version,
        contentLabels = source.contentLabels,
        profileLabels = source.profileLabels,
        keywords = source.keywords,
        screenIds = source.screenIds,
        classifier = if (withModel) trainShared() ?: published?.classifier else null,
        latestApp = source.latestApp,
    )
    val privateKey = KeyFactory.getInstance("EC")
        .generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(KEY_FILE.readText().trim())))
    val file = DatabaseFile.sign(DatabaseFile.encode(data), privateKey)
    DatabaseFile.open(file, publicKey) ?: fail("The app would reject this file: wrong key, or too large")
    DATABASE_FILE.writeBytes(file)
    val model = if (data.classifier == null) "no caption model" else "with caption model"
    data.latestApp?.let {
        println("Older apps will offer ${it.versionName} (${it.versionCode}). Publish release v${it.versionName} first.")
    }
    println("Wrote $DATABASE_FILE, version $version \"${DatabaseNames.nameOf(version)}\", ${file.size} bytes, $model. Push it to main to publish.")
}

/** Trains on every export in training/. Null keeps the model that is already published. */
private fun trainShared(): CaptionClassifier? {
    val book = readExamples()
    println("Examples in $TRAINING_DIR/: ${book.aiCount} AI, ${book.otherCount} other")
    return when (val result = ModelTrainer.train(book.all, base = null)) {
        TrainingResult.NotEnoughExamples -> {
            println("Too few examples to train a model.")
            null
        }
        is TrainingResult.NotReliable -> {
            println("Model not reliable enough, left out: ${result.evaluation}")
            null
        }
        is TrainingResult.Ready -> {
            println("Model passed: ${result.evaluation}")
            result.classifier
        }
    }
}

private fun readExamples(): ExampleBook {
    val book = ExampleBook(maxPerSide = Int.MAX_VALUE)
    TRAINING_DIR.listFiles { file -> file.extension == "tsv" }.orEmpty().sorted().forEach { file ->
        file.forEachLine { line -> LearningExample.decode(line)?.let { book.add(it) } }
    }
    return book
}

private fun appPublicKey(): PublicKey {
    val encoded = Regex("PUBLIC_KEY = \"([^\"]+)\"").find(APP_KEY_FILE.readText())?.groupValues?.get(1)
        ?: fail("No public key in $APP_KEY_FILE")
    return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(encoded)))
}

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(1)
}
