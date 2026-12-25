import me.modmuss50.mpp.platforms.modrinth.ModrinthEnvironment
import xyz.jpenilla.resourcefactory.fabric.Environment

plugins {
  id("squaremap.platform.loom")
  alias(libs.plugins.resource.factory.fabric)
}

loom {
  accessWidenerPath = layout.projectDirectory.file("src/main/resources/squaremap-fabric.accesswidener")
  mods.register("squaremap") {
    sourceSet("main")
    dependency((dependencies.create(projects.squaremapCommon) as ModuleDependency).apply { isTransitive = false })
  }
}

dependencies {
  minecraft(libs.minecraft)
  implementation(libs.fabricLoader)
  implementation(libs.fabricApi)

  shade(projects.squaremapCommon)

  implementation(libs.adventurePlatformFabric)
  include(libs.adventurePlatformFabric)

  implementation(libs.fabricPermissionsApi)
  include(libs.fabricPermissionsApi)
}

tasks.shadowJar {
  archiveFileName = productionJarName(libs.versions.minecraft)
}

tasks.withType<net.fabricmc.loom.task.AbstractRunTask>().configureEach {
  runProps(layout, providers).forEach { (key, value) ->
    systemProperty(key, value)
  }
}

fabricModJson {
  id = "squaremap"
  name = "squaremap"
  author("jmp")
  contact {
    homepage = githubUrl
    sources = githubUrl
    issues = githubUrl.map { "${it}issues/" }
  }
  environment = Environment.ANY
  mainEntrypoint("xyz.jpenilla.squaremap.fabric.SquaremapFabricInitializer")
  mitLicense()
  mixin("squaremap-fabric.mixins.json")
  accessWidener = "squaremap-fabric.accesswidener"
  depends("fabric-api", "*")
  depends("fabricloader", ">=${libs.versions.fabricLoader.get()}")
  depends("minecraft", libs.versions.minecraft.get())
  depends("adventure-platform-fabric", "*")
  recommends("moonrise", "*")
}

publishMods.modrinth {
  environment = ModrinthEnvironment.SERVER_ONLY_CLIENT_OPTIONAL
  minecraftVersions.add(libs.versions.minecraft)
  modLoaders.add("fabric")
  requires("fabric-api")
  optional("moonrise-opt")
}
