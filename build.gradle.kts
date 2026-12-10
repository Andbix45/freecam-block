plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.21"
}

group = "dev.andbix"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    paperweight.paperDevBundle("26.3.build.263-stable")
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))
tasks.compileJava {
    options.release.set(25)
    options.encoding = "UTF-8"
}
