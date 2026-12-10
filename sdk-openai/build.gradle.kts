plugins { `java-library` }
java { toolchain { languageVersion.set(JavaLanguageVersion.of(17)) } }
dependencies {
    implementation("com.openai:openai-java:4.117.0")
    testImplementation("junit:junit:4.13.2")
}
