package dev.kotoba.launcher;

/** The station chooses only a train sprite; scene, clock, weather, and playback are separate. */
final class TrainRoster {
  static final String PREF = "trainStationModel";

  enum Model {
    BLUE_BULLET(0xffeeeade, 0xff3074a5),
    COPPER_DIESEL(0xff903627, 0xfff1b56a),
    YELLOW_INSPECTION(0xfff8ce32, 0xff315e82),
    FALCON_EXPRESS(0xffe6e9ef, 0xffbc373e),
    AURORA_EXPRESS(0xff203c56, 0xff7ae1bc),
    MAPLE_LIMITED(0xfff5e4c3, 0xffbe452e),
    MOONSTREAM(0xff899ec9, 0xfff3d167),
    COASTAL_NOSE(0xffd8eeeb, 0xff007e86),
    METRO_LOOP(0xffc7ddda, 0xff327b61),
    HARBOR_TRAM(0xffe7c488, 0xff235b82),
    SKY_MONORAIL(0xffe4eded, 0xff5e4ca4),
    NIGHT_SUBWAY(0xff555c76, 0xffdd789e),
    HILLSIDE_FUNI(0xffa54436, 0xfff4dc99),
    STEAM_MOGUL(0xff394a43, 0xffb57945),
    SNOW_PLOW(0xffe96e3b, 0xffe8e9ec),
    WOODEN_INTERURBAN(0xff9a6037, 0xffffd78e),
    DESERT_RAILCAR(0xffead3a7, 0xffb76835),
    NIGHT_SLEEPER(0xff263956, 0xffd6b47b),
    FREIGHT_CONTAINER(0xff4d676d, 0xffde9a49),
    CIRCUS_CABOOSE(0xffae3e52, 0xfff8c74e),
    RAIL_CRANE(0xffe9ad35, 0xff485361),
    MOUNTAIN_RACK(0xff32635c, 0xffe9be6e),
    GLASS_OBSERVATORY(0xff8ccfdb, 0xff4b617d);

    final int bodyColor, stripeColor;

    Model(int bodyColor, int stripeColor) {
      this.bodyColor = bodyColor;
      this.stripeColor = stripeColor;
    }
  }

  enum Choice {
    BLUE_BULLET("blue_bullet", "青帯の高速列車", "あおおびのこうそくれっしゃ", "Blue Bullet",
        "The original Japanese-inspired white train with a blue stripe.", Model.BLUE_BULLET),
    COPPER_DIESEL("copper_diesel", "銅色の機関車", "どういろのきかんしゃ", "Copper Diesel",
        "An American-inspired locomotive with a copper nose and a silver coach.", Model.COPPER_DIESEL),
    YELLOW_INSPECTION("yellow_inspection", "黄色い検測車", "きいろいけんそくしゃ", "Yellow Inspection",
        "A bright yellow train inspired by railway inspection crews.", Model.YELLOW_INSPECTION),
    FALCON_EXPRESS("falcon_express", "隼形の高速列車", "はやぶさがたのこうそくれっしゃ", "Falcon Express",
        "A sharp-nosed express with a red flash and a low-slung profile.", Model.FALCON_EXPRESS),
    AURORA_EXPRESS("aurora_express", "極光特急", "きょっこうとっきゅう", "Aurora Express",
        "An express with a raised window dome and cool northern-light colors.", Model.AURORA_EXPRESS),
    MAPLE_LIMITED("maple_limited", "楓の特急", "かえでのとっきゅう", "Maple Limited",
        "A two-car intercity express in cream and autumn red.", Model.MAPLE_LIMITED),
    MOONSTREAM("moonstream", "月影の高速列車", "つきかげのこうそくれっしゃ", "Moonstream",
        "A silver-blue night express with a distinctive forked aerial.", Model.MOONSTREAM),
    COASTAL_NOSE("coastal_nose", "海岸の高速列車", "かいがんのこうそくれっしゃ", "Coastal Arrow",
        "A sea-green coastal express with a wave-shaped roof and viewing pod.", Model.COASTAL_NOSE),
    METRO_LOOP("metro_loop", "環状線の電車", "かんじょうせんのでんしゃ", "Metro Loop",
        "A boxy commuter train for a busy city loop.", Model.METRO_LOOP),
    HARBOR_TRAM("harbor_tram", "港の路面電車", "みなとのろめんでんしゃ", "Harbor Tram",
        "An articulated streetcar for harbor stops and waterfront streets.", Model.HARBOR_TRAM),
    SKY_MONORAIL("sky_monorail", "空のモノレール", "そらのものれーる", "Sky Monorail",
        "A single-rail shuttle that straddles its own elevated beam.", Model.SKY_MONORAIL),
    NIGHT_SUBWAY("night_subway", "夜の地下鉄", "よるのちかてつ", "Night Subway",
        "A late-night subway train with a stepped front and rose-colored stripe.", Model.NIGHT_SUBWAY),
    HILLSIDE_FUNI("hillside_funi", "坂のケーブルカー", "さかのけーぶるかー", "Hillside Funicular",
        "A sloped cable car designed for a steep neighborhood climb.", Model.HILLSIDE_FUNI),
    STEAM_MOGUL("steam_mogul", "蒸気機関車", "じょうききかんしゃ", "Steam Mogul",
        "An old steam engine with a tender, tall stack, and coupled driving wheels.", Model.STEAM_MOGUL),
    SNOW_PLOW("snow_plow", "除雪列車", "じょせつれっしゃ", "Snow Plow",
        "A high-visibility work train with a wedge for clearing the line.", Model.SNOW_PLOW),
    WOODEN_INTERURBAN("wooden_interurban", "木造の郊外電車", "もくぞうのこうがいでんしゃ", "Wooden Interurban",
        "A wooden electric car with a rooftop trolley pole.", Model.WOODEN_INTERURBAN),
    DESERT_RAILCAR("desert_railcar", "砂漠の気動車", "さばくのきどうしゃ", "Desert Railcar",
        "A self-powered railcar in sand and copper with a rounded nose.", Model.DESERT_RAILCAR),
    NIGHT_SLEEPER("night_sleeper", "夜行寝台列車", "やこうしんだいれっしゃ", "Night Sleeper",
        "A midnight-blue passenger train with an observation dome.", Model.NIGHT_SLEEPER),
    FREIGHT_CONTAINER("freight_container", "コンテナ貨物列車", "こんてなかもつれっしゃ", "Container Freight",
        "A freight train hauling double-stacked containers.", Model.FREIGHT_CONTAINER),
    CIRCUS_CABOOSE("circus_caboose", "曲芸団の緩急車", "きょくげいだんのかんきゅうしゃ", "Circus Caboose",
        "A red-and-gold circus caboose with a raised lookout.", Model.CIRCUS_CABOOSE),
    RAIL_CRANE("rail_crane", "クレーン作業車", "くれーんさぎょうしゃ", "Rail Crane",
        "An amber maintenance vehicle with a crane mounted on a railcar.", Model.RAIL_CRANE),
    MOUNTAIN_RACK("mountain_rack", "ラック式登山列車", "らっくしきとざんれっしゃ", "Mountain Rack",
        "A climbing train inspired by cog railways on steep routes.", Model.MOUNTAIN_RACK),
    GLASS_OBSERVATORY("glass_observatory", "ガラスの展望列車", "がらすのてんぼうれっしゃ", "Glass Observatory",
        "A sightseeing train with a panoramic observation cabin.", Model.GLASS_OBSERVATORY);

    final String stored, title, reading, english, explanation;
    final Model model;

    Choice(String stored, String title, String reading, String english, String explanation, Model model) {
      this.stored = stored;
      this.title = title;
      this.reading = reading;
      this.english = english;
      this.explanation = explanation;
      this.model = model;
    }
  }

  private static final Choice[] CHOICES = Choice.values();

  private TrainRoster() {}

  static Choice read(String stored) {
    if (stored != null) for (Choice choice : CHOICES)
      if (choice.stored.equals(stored)) return choice;
    // Existing 'auto' choices used the same model; keep their visible train.
    return Choice.BLUE_BULLET;
  }
}
