package dev.noir.launcher;

/** A family of typefaces the user can give to a theme, for its figures and titles or for its texts. */
final class Face {
    final String key, name;
    /** from the thinnest to the boldest, as in Theme.fonts */
    final String[] files;
    /** see Theme.figure */
    final float figure;
    /** fit for small texts */
    final boolean reads;

    private Face(String key, String name, float figure, boolean reads, String... files) {
        this.key = key; this.name = name; this.figure = figure; this.reads = reads; this.files = files;
    }

    private static Face of(String key, String name, float figure, String file) {
        return new Face(key, name, figure, true, file + "-Light.ttf", file + "-Light.ttf", file + "-Regular.ttf", file + "-Medium.ttf", file + "-SemiBold.ttf");
    }

    static final Face[] ALL = {
        new Face("inter", "Inter", 1, true, Theme.INTER),
        of("geist", "Geist", 0.94f, "Geist"),
        of("google", "Google Sans", 0.96f, "GoogleSansFlex-Round"),
        of("grotesk", "Space Grotesk", 0.92f, "SpaceGrotesk"),
        of("plex", "Nyx Sans", 0.92f, "NyxSans"),
        of("barlow", "Barlow", 1.04f, "Barlow"),
        of("saira", "Nyx étroit", 1.14f, "NyxNarrow"),
        new Face("newsreader", "Newsreader", 0.97f, true, "Newsreader-Display-Light.ttf", "Newsreader-Display-Light.ttf", "Newsreader-Text-Regular.ttf", "Newsreader-Text-Medium.ttf", "Newsreader-Display-Medium.ttf"),
        of("mono", "JetBrains Mono", 0.88f, "JetBrainsMono"),
        of("race", "Barlow penché", 1.16f, "BarlowRace"),
        of("jost", "Jost", 0.96f, "Jost"),
        new Face("marcellus", "Nyx Roman", 0.92f, false, "NyxRoman-Regular.ttf", "NyxRoman-Regular.ttf", "Jost-Regular.ttf", "Jost-Medium.ttf", "NyxRoman-Regular.ttf"),
        of("nunito", "Nunito", 0.92f, "Nunito"),
        of("josefin", "Nyx Déco", 1.04f, "NyxDeco"),
        new Face("cabin", "Cabin", 0.96f, true, "Cabin-Regular.ttf", "Cabin-Regular.ttf", "Cabin-Regular.ttf", "Cabin-Medium.ttf", "Cabin-SemiBold.ttf"),
        of("outfit", "Outfit", 0.90f, "Outfit"),
        of("overpass", "Overpass", 0.90f, "Overpass"),
        of("chakra", "Chakra Petch", 0.94f, "Chakra"),
        new Face("b612", "B612", 0.84f, true, "B612-Regular.ttf", "B612-Regular.ttf", "B612-Regular.ttf", "B612-Regular.ttf", "B612-Bold.ttf"),
        new Face("sharetech", "Nyx Tech", 1.08f, true, "NyxTech-Regular.ttf", "NyxTech-Regular.ttf", "NyxTech-Regular.ttf", "NyxTech-Regular.ttf", "NyxTech-Regular.ttf"),
        new Face("segment", "Segments", 0.98f, false, "NyxSegment-Light.ttf", "NyxSegment-Light.ttf", "Chakra-Regular.ttf", "Chakra-Medium.ttf", "NyxSegment-SemiBold.ttf"),
        new Face("tilt", "Néon", 0.98f, false, "TiltNeon-Regular.ttf", "TiltNeon-Regular.ttf", "Outfit-Regular.ttf", "Outfit-Medium.ttf", "TiltNeon-Regular.ttf"),
        new Face("stencil", "Pochoir", 0.84f, false, "SairaStencil-Regular.ttf", "SairaStencil-Regular.ttf", "Saira-Regular.ttf", "Saira-Medium.ttf", "Saira-SemiBold.ttf"),
        of("figtree", "Figtree", 0.94f, "Figtree"),
        of("titillium", "Titillium", 1.00f, "Titillium"),
        of("sora", "Sora", 0.86f, "Sora"),
        of("oxanium", "Oxanium", 0.92f, "Oxanium"),
        of("archivo", "Archivo large", 0.86f, "ArchivoWide"),
        of("redhat", "Red Hat Mono", 0.90f, "RedHatMono"),
        new Face("kanit", "Kanit penché", 0.95f, true, "KanitRace-Medium.ttf", "KanitRace-Medium.ttf", "KanitRace-Regular.ttf", "KanitRace-Medium.ttf", "KanitRace-SemiBold.ttf"),
        of("race2", "Saira penché", 1.12f, "SairaRace"),
        new Face("matrix", "Points", 0.92f, false, "NyxMatrix-Light.ttf", "NyxMatrix-Light.ttf", "Oxanium-Regular.ttf", "Oxanium-Medium.ttf", "NyxMatrix-SemiBold.ttf"),
        new Face("pixel", "Pixels", 0.88f, false, "NyxPixel-Regular.ttf", "NyxPixel-Regular.ttf", "SpaceGrotesk-Regular.ttf", "SpaceGrotesk-Medium.ttf", "NyxPixel-SemiBold.ttf"),
        of("lexend", "Lexend", 0.86f, "Lexend"),
        of("barlowc", "Barlow étroit", 1.22f, "BarlowCond"),
        of("urbanist", "Urbanist", 0.98f, "Urbanist"),
        of("sofia", "Sofia Sans", 1.02f, "SofiaSemi"),
        of("montserrat", "Montserrat", 0.86f, "Montserrat"),
        of("rajdhani", "Rajdhani", 1.12f, "Rajdhani"),
        of("exo", "Exo", 0.95f, "Exo2"),
        new Face("audiowide", "Nyx Wide", 0.65f, false, "NyxWide-Regular.ttf", "NyxWide-Regular.ttf", "Exo2-Regular.ttf", "Exo2-Medium.ttf", "Exo2-SemiBold.ttf"),
        new Face("archivor", "Archivo penché", 0.84f, false, "ArchivoRace-Medium.ttf", "ArchivoRace-Medium.ttf", "Geist-Regular.ttf", "Geist-Medium.ttf", "ArchivoRace-SemiBold.ttf"),
        new Face("doto", "Doto", 0.92f, false, "Doto-Round.ttf", "Doto-Round.ttf", "Geist-Regular.ttf", "Geist-Medium.ttf", "Geist-SemiBold.ttf") };

    /** null: none of that name, the theme keeps its own */
    static Face named(String key) {
        for (Face f : ALL) if (f.key.equals(key)) return f;
        return null;
    }
}
