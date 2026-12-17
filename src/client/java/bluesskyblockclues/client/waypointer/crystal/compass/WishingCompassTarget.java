// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.crystal.compass;

import bluesskyblockclues.client.waypointer.crystal.CrystalHollowsStructure;

public enum WishingCompassTarget {
    GOBLIN_QUEEN,
    GOBLIN_KING,
    BAL,
    JUNGLE_TEMPLE,
    ODAWA,
    PRECURSOR_CITY,
    MINES_OF_DIVAN,
    CRYSTAL_NUCLEUS;

    public CrystalHollowsStructure structure() {
        return switch (this) {
            case GOBLIN_QUEEN -> CrystalHollowsStructure.GOBLIN_QUEENS_DEN;
            case GOBLIN_KING -> CrystalHollowsStructure.KING_YOLKAR;
            case BAL -> CrystalHollowsStructure.KHAZAD_DUM;
            case JUNGLE_TEMPLE -> CrystalHollowsStructure.JUNGLE_TEMPLE;
            case ODAWA -> CrystalHollowsStructure.ODAWA;
            case PRECURSOR_CITY -> CrystalHollowsStructure.LOST_PRECURSOR_CITY;
            case MINES_OF_DIVAN -> CrystalHollowsStructure.MINES_OF_DIVAN;
            case CRYSTAL_NUCLEUS -> CrystalHollowsStructure.CRYSTAL_NUCLEUS;
        };
    }
}
