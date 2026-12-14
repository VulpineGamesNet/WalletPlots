plugins {
	id("mod-platform")
	id("net.neoforged.moddev.legacyforge")
}

stonecutter {
	val (version, loader) = current.project.split('-', limit = 2)
	properties.tags(version, loader)

	replacements.string(current.parsed >= "1.21.11") {
		replace("ResourceLocation", "Identifier")
		replace("location()", "identifier()")
	}
}

platform {
	loader = "forge"
	dependencies {
		required("minecraft") {
			forgeLikeVersionRange = prop("deps.minecraft")
		}
		required("wallet") {
			curseforge = "wallet-economy" // CurseForge project "Wallet Economy"
			forgeLikeVersionRange.set("[0.1.0,)")
		}
		required("forge") {
			forgeLikeVersionRange.set("[1,)")
		}
	}
}

legacyForge {
	version = "${prop("deps.minecraft")}-${prop("deps.forge")}"

	validateAccessTransformers = true

	accessTransformers.from(
		rootProject.file("src/main/resources/aw/${sc.current.version}.cfg")
	)

	runs {
		register("client") {
			client()
			gameDirectory = file("run/")
			ideName = "Forge Client (${sc.current.version})"
			programArgument("--username=Dev")
		}
		register("server") {
			server()
			gameDirectory = file("run/")
			ideName = "Forge Server (${sc.current.version})"
		}
	}


	mods {
		register(prop("mod.id")) {
			sourceSet(sourceSets["main"])
		}
	}
}

repositories {
	mavenCentral()
	strictMaven("https://api.modrinth.com/maven", "maven.modrinth") { name = "Modrinth" }
}

dependencies {
	// implementation(libs.moulberry.mixinconstraints)
	// jarJar(libs.moulberry.mixinconstraints)
}

sourceSets {
	main {
		resources.srcDir(
			"${rootDir}/versions/datagen/${sc.current.version.split("-")[0]}/src/main/generated"
		)
	}
}

tasks.named("createMinecraftArtifacts") {
	dependsOn(tasks.named("stonecutterGenerate"))
}


// Compile against the sibling Wallet build for this exact target.
dependencies {
	compileOnly(fileTree("${providers.environmentVariable("WALLET_PROJECT_DIR").orElse("${rootDir}/../Wallet").get()}/versions/${sc.current.project}/build/libs") {
		include("wallet-*+*.jar")
		exclude("*sources*", "*javadoc*")
	})
}

// Forge 1.20.1 runs on SRG names, so the mixins need a refmap. The annotation processor writes it,
// and the mixin config gets a "refmap" entry only in the Forge jar (NeoForge and Fabric don't need one;
// Loom adds its own).
mixin {
	add(sourceSets["main"], "${prop("mod.id")}.refmap.json")
	config("${prop("mod.id")}.mixins.json")
	config("${prop("mod.id")}.compat.mixins.json")
}

dependencies {
	annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
}

tasks.named<ProcessResources>("processResources") {
	// Locals, not script properties: the configuration cache can't serialize the script object.
	val modId = prop("mod.id")
	val refmapLine = "  \"refmap\": \"$modId.refmap.json\","
	inputs.property("refmapLine", refmapLine)
	filesMatching("$modId*.mixins.json") {
		filter { line -> if (line.trimStart().startsWith("\"package\"")) "$line\n$refmapLine" else line }
	}
}
