package dev.kotoba.launcher;

/** The station chooses only a train sprite; scene, clock, weather, and playback are separate. */
final class TrainRoster {
  static final String PREF = "trainStationModel";

  enum Model {
    BLUE_BULLET(0xffeeeade, 0xff3074a5),
    COPPER_DIESEL(0xff903627, 0xfff1b56a),
    YELLOW_INSPECTION(0xfff8ce32, 0xff315e82);

    final int bodyColor, stripeColor;

    Model(int bodyColor, int stripeColor) {
      this.bodyColor = bodyColor;
      this.stripeColor = stripeColor;
    }
  }

  enum Choice {
    AUTO("auto", "おまかせ", "おまかせ", "Auto",
        "Use the original train in either city.", Model.BLUE_BULLET),
    BLUE_BULLET("blue_bullet", "青帯の高速列車", "あおおびのこうそくれっしゃ", "Blue Bullet",
        "The original Japanese-inspired white train with a blue stripe.", Model.BLUE_BULLET),
    COPPER_DIESEL("copper_diesel", "銅色の機関車", "どういろのきかんしゃ", "Copper Diesel",
        "An American-inspired locomotive with a copper nose and a silver coach.", Model.COPPER_DIESEL),
    YELLOW_INSPECTION("yellow_inspection", "黄色い検測車", "きいろいけんそくしゃ", "Yellow Inspection",
        "A bright yellow train inspired by railway inspection crews.", Model.YELLOW_INSPECTION);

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

  private TrainRoster() {}

  static Choice read(String stored) {
    if (stored == null) return Choice.AUTO;
    switch (stored) {
      case "blue_bullet": return Choice.BLUE_BULLET;
      case "copper_diesel": return Choice.COPPER_DIESEL;
      case "yellow_inspection": return Choice.YELLOW_INSPECTION;
      default: return Choice.AUTO;
    }
  }
}
