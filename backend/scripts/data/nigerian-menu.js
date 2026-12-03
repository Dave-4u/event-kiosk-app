// nigerian-menu.js — the Nigerian dishes, drinks and sample events used by "npm run db:add:nigerian".
// Food shows first in the app, then drinks, in the order written here. Edit freely: the script skips anything already there.
// The app has no price or tag fields, so alcoholic drinks start their description with "Alcoholic (18+)".

const A = 'Alcoholic (18+). '; // the label put in front of every alcoholic drink's description
const P = 'protein'; // v1.3: marks a dish from the "Proteins and grills" part below, so the app shows it under Protein
const S = 'small_chops'; // v1.3: marks a dish from the "Small chops" and "Desserts" parts, shown under "Small chops & snacks"
// v1.3: dishes with no third value are plain Food (rice, soups, swallows, sides). Drinks are split by the "Alcoholic (18+)" label.

const FOOD = [ // every food item: [name, short description, section (only for Protein / Small chops; empty = Food)]
  // ---- Rice ----
  ['Party Jollof Rice', 'Smoky, firewood-style jollof with that proper "bottom-pot" flavour.'], // the classic
  ['Native Jollof (Palm Oil Rice)', 'Palm oil rice with smoked fish, crayfish and ugu. Tastes like home.'], // village-style jollof
  ['Nigerian Fried Rice', 'Colourful fried rice with liver, prawns, carrots, peas and sweetcorn.'], // party fried rice
  ['Coconut Rice', 'Rice cooked in fresh coconut milk, lightly spiced and fragrant.'], // coconut rice
  ['Ofada Rice with Ayamase', 'Local ofada rice with fiery green pepper "designer" stew and assorted meat.'], // ofada + ayamase
  ['White Rice and Chicken Stew', 'Fluffy white rice with rich tomato and pepper stew.'], // simple and safe
  ['Jollof Spaghetti', 'Spaghetti cooked jollof-style with peppers and minced beef.'], // party favourite
  // ---- Soups (pick a swallow below) ----
  ['Egusi Soup', 'Melon seed soup with spinach, assorted meat and stockfish.'], // egusi
  ['Efo Riro', 'Yoruba spinach stew loaded with peppers, locust beans and assorted meat.'], // efo riro
  ['Ogbono Soup', 'Draw soup made with ogbono seeds, okra leaves and assorted meat.'], // ogbono
  ['Banga Soup', 'Delta palm-nut soup with fresh fish and beletete spice.'], // banga
  ['Afang Soup', 'Efik favourite with afang and waterleaf, periwinkle and beef.'], // afang
  ['Edikang Ikong', 'Rich Calabar vegetable soup with ugu, waterleaf and assorted meat.'], // edikang ikong
  ['Oha Soup', 'Igbo soup with tender oha leaves, cocoyam and stockfish.'], // oha
  ['Okra Soup', 'Fresh chopped okra with seafood, smoked fish and a little pepper.'], // okra
  ['Ofe Nsala (White Soup)', 'Light, peppery white soup with catfish and utazi.'], // nsala
  ['Bitterleaf Soup (Ofe Onugbu)', 'Washed bitterleaf in a cocoyam-thickened soup with assorted meat.'], // onugbu
  ['Gbegiri and Ewedu', 'Bean soup and jute leaf soup with buka stew, Ibadan style.'], // amala partner
  // ---- Swallows ----
  ['Pounded Yam', 'Soft, stretchy pounded yam. Best with egusi or edikang ikong.'], // swallow
  ['Eba (Garri)', 'Yellow garri eba, made fresh. Perfect with okra or ogbono.'], // swallow
  ['Amala', 'Dark yam-flour amala. Lovely with ewedu and gbegiri.'], // swallow
  ['Semovita (Semo)', 'Smooth semolina swallow for any soup.'], // swallow
  ['Fufu (Akpu)', 'Fermented cassava fufu, soft and light.'], // swallow
  ['Wheat Swallow', 'Light wheat swallow for those watching their carbs.'], // swallow
  // ---- Proteins and grills ----
  ['Beef Suya', 'Thin beef strips with yaji spice, onions and tomatoes. Spicy!', P], // suya
  ['Chicken Suya', 'Grilled chicken skewers rubbed with suya spice.', P], // chicken suya
  ['Asun (Peppered Goat Meat)', 'Smoky grilled goat meat tossed in hot pepper sauce. Spicy!', P], // asun
  ['Peppered Chicken', 'Fried chicken tossed in a hot pepper and onion sauce.', P], // peppered chicken
  ['Peppered Turkey', 'Juicy turkey wings in spicy pepper sauce.', P], // peppered turkey
  ['Grilled Croaker Fish', 'Whole croaker grilled with pepper sauce, plantain and onions.', P], // grilled fish
  ['Goat Meat Pepper Soup', 'Hot, peppery broth with tender goat meat and uziza. Great when it rains.', P], // pepper soup
  ['Catfish Pepper Soup (Point and Kill)', 'Fresh catfish in a spicy, aromatic pepper soup.', P], // catfish pepper soup
  ['Nkwobi', 'Cow foot in spicy palm oil sauce with utazi, served in a wooden bowl.', P], // nkwobi
  ['Isi Ewu', 'Goat head in spicy ugba and palm oil sauce. An Igbo party classic.', P], // isi ewu
  ['Gizzard Stew', 'Chicken gizzards simmered in peppery tomato stew.', P], // gizzard
  ['Assorted Meat', 'Beef, shaki, kpomo and roundabout in pepper sauce.', P], // assorted
  ['Fried Fish', 'Crispy fried titus fish with pepper sauce.', P], // fried fish
  // ---- Small chops ----
  ['Puff-Puff', 'Warm, soft, slightly sweet dough balls.', S], // small chops
  ['Samosa', 'Crispy pastry filled with spiced minced beef.', S], // small chops
  ['Spring Rolls', 'Golden rolls stuffed with vegetables.', S], // small chops
  ['Mosa', 'Sweet ripe-plantain fritters.', S], // small chops
  ['Gizdodo', 'Gizzard and fried plantain in pepper sauce.', S], // small chops
  ['Meat Pie', 'Buttery pastry with minced meat, potato and carrot.', S], // small chops
  ['Chicken Pie', 'Flaky pie filled with creamy chicken.', S], // small chops
  ['Sausage Roll', 'Crispy pastry wrapped around a sausage.', S], // small chops
  ['Scotch Egg', 'Boiled egg wrapped in seasoned meat and fried crisp.', S], // small chops
  ['Chin Chin', 'Crunchy, sweet fried dough bites. Hard to stop eating.', S], // small chops
  ['Peppered Snail', 'Big snails in spicy pepper sauce. Spicy!', S], // small chops
  ['Small Chops Platter', 'A bit of everything: puff-puff, samosa, spring roll, gizdodo and chicken.', S], // platter
  // ---- Sides and light meals ----
  ['Dodo (Fried Plantain)', 'Sweet ripe plantain, fried golden.'], // side
  ['Boli (Roasted Plantain)', 'Port Harcourt-style roasted plantain with groundnut or pepper sauce.'], // side
  ['Moi Moi', 'Steamed bean pudding with egg and fish. Vegetarian option available on request.'], // side
  ['Akara', 'Fluffy fried bean cakes, crispy outside, soft inside. Vegetarian.'], // side
  ['Ewa Agoyin', 'Soft mashed beans with dark, spicy agoyin pepper sauce.'], // side
  ['Beans and Plantain (Beans Porridge)', 'Honey beans cooked with palm oil and ripe plantain. Vegetarian.'], // side
  ['Yam Porridge (Asaro)', 'Yam cooked soft in palm oil, peppers and ugu.'], // side
  ['Abacha (African Salad)', 'Shredded cassava with ugba, garden egg and palm oil dressing.'], // side
  ['Fried Yam and Egg Sauce', 'Crispy yam chips with scrambled egg, tomato and pepper sauce.'], // side
  ['Nigerian Salad', 'Coleslaw-style salad with baked beans, egg and salad cream. Vegetarian.'], // side
  ['Coleslaw', 'Fresh cabbage and carrot coleslaw. Vegetarian.'], // side
  // ---- Desserts ----
  ['Fruit Salad', 'Fresh pineapple, watermelon, pawpaw and banana.', S], // dessert
  ['Coconut Candy', 'Sweet, chewy coconut candy, just like the ones from childhood.', S], // dessert
  ['Vanilla Ice Cream', 'Cold, creamy vanilla ice cream.', S], // dessert
  ['Chocolate Cake Slice', 'Moist chocolate cake. The celebrant would approve.', S], // dessert
  ['Doughnut', 'Soft, sugar-dusted doughnut.', S], // dessert
  ['Plantain Chips', 'Crunchy ripe and unripe plantain chips.', S], // dessert / snack
]; // end of FOOD

const DRINKS = [ // every drink: [name, short description]
  // ---- Local drinks ----
  ['Zobo', 'Chilled hibiscus drink with ginger, pineapple and cloves.'], // zobo
  ['Kunu Zaki', 'Creamy millet drink, lightly spiced with ginger.'], // kunu
  ['Kunun Aya (Tiger Nut Drink)', 'Smooth tiger nut milk with dates and coconut.'], // tiger nut
  ['Chapman', 'Nigeria\'s favourite mocktail: Fanta, Sprite, grenadine, cucumber and orange.'], // chapman
  ['Fura da Nono', 'Millet balls in fresh cultured milk, served cold.'], // fura
  ['Soya Milk', 'Fresh, lightly sweetened soya milk.'], // soya
  // ---- Fresh juices and smoothies ----
  ['Fresh Orange Juice', 'Freshly squeezed orange juice.'], // juice
  ['Fresh Pineapple Juice', 'Sweet, freshly blended pineapple.'], // juice
  ['Watermelon Juice', 'Cool watermelon juice with a hint of mint.'], // juice
  ['Pineapple and Ginger Juice', 'Pineapple with a ginger kick.'], // juice
  ['Mixed Fruit Juice (Carton)', 'Chilled carton juice, Chivita / Five Alive style.'], // carton juice
  ['Apple Juice (Carton)', 'Chilled apple juice.'], // carton juice
  ['Tropical Smoothie', 'Mango, pineapple, banana and yoghurt.'], // smoothie
  ['Berry and Banana Smoothie', 'Strawberry, banana and yoghurt blend.'], // smoothie
  ['Parfait Cup', 'Yoghurt, granola and fresh fruit. Half drink, half dessert.'], // parfait
  // ---- Soft drinks, malt and water ----
  ['Coca-Cola', 'Ice-cold Coke, 50cl.'], // soft drink
  ['Fanta Orange', 'Chilled Fanta, 50cl.'], // soft drink
  ['Sprite', 'Chilled Sprite, 50cl.'], // soft drink
  ['Pepsi', 'Ice-cold Pepsi, 50cl.'], // soft drink
  ['7Up', 'Chilled 7Up, 50cl.'], // soft drink
  ['Schweppes Bitter Lemon', 'Fizzy bitter lemon, also great as a mixer.'], // soft drink
  ['Malt Drink', 'Chilled malt (Maltina / Amstel Malta / Malta Guinness).'], // malt
  ['Energy Drink', 'Chilled energy drink, for the dancers.'], // energy drink
  ['Bottled Water', 'Cold table water, 75cl.'], // water
  ['Sparkling Water', 'Chilled sparkling water.'], // water
  ['Hot Tea or Coffee', 'Lipton tea or Nescafe with milk and sugar.'], // hot drink
  // ---- Beers ----
  ['Star Lager', A + 'Cold Star lager, 60cl.'], // beer
  ['Gulder', A + 'Chilled Gulder lager.'], // beer
  ['Trophy Lager', A + 'Chilled Trophy lager.'], // beer
  ['Hero Lager', A + 'Chilled Hero lager.'], // beer
  ['Life Continental Lager', A + 'Chilled Life lager.'], // beer
  ['Heineken', A + 'Ice-cold Heineken.'], // beer
  ['Budweiser', A + 'Chilled Budweiser.'], // beer
  ['Guinness Foreign Extra Stout', A + 'Strong, dark Guinness stout.'], // stout
  ['Legend Extra Stout', A + 'Smooth, dark Legend stout.'], // stout
  ['Smirnoff Ice', A + 'Chilled lemon-flavoured malt drink.'], // ready-to-drink
  // ---- Palm wine and wines ----
  ['Fresh Palm Wine', A + 'Sweet, fresh palm wine, served in a calabash cup.'], // palm wine
  ['Red Wine (Glass)', A + 'Smooth, fruity red wine.'], // wine
  ['White Wine (Glass)', A + 'Crisp, chilled white wine.'], // wine
  ['Rosé Wine (Glass)', A + 'Light, chilled rosé.'], // wine
  ['Sparkling Wine (Glass)', A + 'Bubbly sparkling wine for the toast.'], // sparkling
  ['Champagne (Glass)', A + 'Chilled champagne for the big moment.'], // champagne
  ['Non-Alcoholic Sparkling Grape', 'Alcohol-free bubbly for the toast.'], // non-alcoholic toast
  // ---- Spirits ----
  ['Whisky (Single Shot)', A + 'Scotch whisky, neat, on the rocks or with soda.'], // spirit
  ['Brandy (Single Shot)', A + 'Smooth brandy, neat or with Coke.'], // spirit
  ['Vodka (Single Shot)', A + 'Vodka with orange juice, tonic or neat.'], // spirit
  ['Gin and Tonic', A + 'Gin with tonic water, lime and ice.'], // spirit
  ['Dark Rum (Single Shot)', A + 'Dark rum, neat or with Coke.'], // spirit
  ['Tequila Shot', A + 'Tequila with salt and lime.'], // spirit
  ['Cream Liqueur', A + 'Baileys-style cream liqueur over ice.'], // liqueur
  // ---- Cocktails ----
  ['Chapman with a Kick', A + 'Our classic Chapman with a splash of vodka.'], // cocktail
  ['Mojito', A + 'White rum, fresh mint, lime and soda.'], // cocktail
  ['Long Island Iced Tea', A + 'Strong mix of five spirits with cola. Sip slowly!'], // cocktail
  ['Pina Colada', A + 'Rum, pineapple and coconut cream.'], // cocktail
  ['Zobo Sangria', A + 'Zobo with red wine and fresh fruit.'], // cocktail
  ['Virgin Mojito', 'Fresh mint, lime and soda. No alcohol.'], // mocktail
]; // end of DRINKS

const EVENTS = [ // sample upcoming events: [name, venue, date YYYY-MM-DD]
  ['Corporate End-of-Year Dinner', 'Transcorp Hilton, Maitama, Abuja', '2026-12-12'], // year-end gala
  ['Adeyemi & Okafor Wedding Reception', 'Eko Hotel & Suites, Victoria Island, Lagos', '2026-12-19'], // wedding
  ["Mama Ngozi's 50th Birthday", 'Hotel Presidential, Port Harcourt', '2027-01-16'], // birthday
  ["Baby Tobi's Naming Ceremony", 'Novotel, GRA Phase 2, Port Harcourt', '2027-02-06'], // naming
  ['Harvest Thanksgiving Service & Lunch', 'Church Hall, Wuse II, Abuja', '2027-03-07'], // harvest
  ['Class of 2027 Graduation Party', 'Landmark Event Centre, Victoria Island, Lagos', '2027-03-27'], // graduation
]; // end of EVENTS

module.exports = { FOOD, DRINKS, EVENTS, ALCOHOL_LABEL: A, PROTEIN: P, SMALL_CHOPS: S }; // share with the script and tests (v1.3 adds the two section names)
