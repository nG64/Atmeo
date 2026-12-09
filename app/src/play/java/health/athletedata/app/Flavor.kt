package health.athletedata.app

/** Google-Play-Variante: Updates kommen ausschließlich über Google Play. */
object Flavor {
    const val GITHUB = false
    fun githubInstaller(ctx: android.content.Context): GithubInstaller? = null
}
