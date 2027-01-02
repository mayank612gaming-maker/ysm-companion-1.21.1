package com.mayank.aicompanion.ai;

import com.mayank.aicompanion.entity.CompanionEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ultra-Smart Built-in Offline Female AI Brain.
 * Understands English, Hindi (Devanagari), and Hinglish naturally — replies like a real, witty,
 * expressive female Minecraft player teammate while executing real in-game actions!
 */
public class OfflineFemaleBrain {
    private static final Random RNG = new Random();
    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)");

    public enum Lang {
        ENGLISH, HINGLISH, HINDI
    }

    public static class BrainResult {
        public final String reply;
        public final List<String> actions;

        public BrainResult(String reply, List<String> actions) {
            this.reply = reply;
            this.actions = actions;
        }
    }

    private static final String[] HINGLISH_MARKERS = {
            "kya", "kaisi", "kaise", "kar", "rahi", "raha", "rahe", "aao", "aaja", "chalo", "chal",
            "mere", "mera", "meri", "saath", "sath", "ruk", "ruko", "yahi", "yahan", "wahan", "wahi",
            "maro", "maaro", "maar", "tod", "todo", "kaat", "kaato", "khod", "khodo", "nikal",
            "dedo", "de", "do", "mujhe", "saman", "sara", "sab", "ghar", "sojao", "sona", "khana",
            "khao", "kha", "bhai", "yaar", "arre", "are", "haan", "han", "nahi", "mat", "batao",
            "kahan", "kitni", "kitna", "badi", "chhoti", "choti", "lambi", "bachao", "idhar", "udhar",
            "paas", "pas", "mast", "pagal", "shabash", "suno", "sun", "bolo", "jaldi", "abhi",
            "thoda", "heera", "lakdi", "loha", "patthar", "koyla", "sona", "roshni", "kudo", "chup",
            "naam", "rakh", "band", "chhod", "bas", "tum", "tu", "aap", "main", "hum", "accha",
            "achha", "theek", "thik", "jao", "dekho", "baat", "dost", "pyari", "gussa", "maaf",
            "shukriya", "dhanyawad", "raat", "din", "dar", "khatam", "ladki", "ghumo", "ghum"
    };

    public static Lang detectLanguage(String text) {
        if (text == null || text.isBlank()) return Lang.HINGLISH;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '\u0900' && c <= '\u097F') {
                return Lang.HINDI;
            }
        }
        String clean = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ");
        String[] words = clean.split("\\s+");
        int hits = 0;
        for (String w : words) {
            if (w.isEmpty()) continue;
            for (String m : HINGLISH_MARKERS) {
                if (w.equals(m)) {
                    hits++;
                    break;
                }
            }
        }
        return hits >= 1 ? Lang.HINGLISH : Lang.ENGLISH;
    }

    public static BrainResult process(CompanionEntity comp, ServerPlayerEntity owner, String rawMessage) {
        Lang lang = detectLanguage(rawMessage);
        String lower = rawMessage.toLowerCase(Locale.ROOT).trim();
        String name = comp.getCompanionName();
        String ownerName = owner != null ? owner.getName().getString() : "Player";
        List<String> actions = new ArrayList<>();

        // 1. RENAME via chat ("mariya apna naam neha rakh lo" / "mariya rename yourself to aria")
        if (containsAny(lower, "rename", "apna naam", "naam rakh", "call yourself", "change your name", "नाम रख")) {
            String newName = extractNewName(rawMessage, name);
            if (newName != null && !newName.isBlank()) {
                actions.add("RENAME:" + newName);
                actions.add("WAVE");
                return new BrainResult(pick(lang,
                        "Ooh I love that! Call me " + newName + " from now on!",
                        "Arre nice name! Ab se main " + newName + " hoon, usi naam se bulana!",
                        "अरे मस्त नाम है! अब से मुझे " + newName + " बुलाना!"
                ), actions);
            }
        }

        // 2. SIZE CHANGE ("mariya size 2.5" / "badi ho jao" / "chhoti ho jao")
        if (containsAny(lower, "size", "height", "badi ho", "chhoti ho", "choti ho", "lambi ho", "giant", "tiny", "grow", "shrink", "बड़ी हो", "छोटी हो")) {
            Matcher m = NUMBER_PATTERN.matcher(lower);
            if (m.find()) {
                try {
                    float val = Math.max(1.0F, Math.min(3.0F, Float.parseFloat(m.group(1))));
                    actions.add("SIZE:" + String.format(Locale.ROOT, "%.1f", val));
                    return new BrainResult(pick(lang,
                            "Done! Changed my height to " + String.format(Locale.ROOT, "%.1f", val) + " blocks!",
                            "Ho gaya! Ab meri height " + String.format(Locale.ROOT, "%.1f", val) + " blocks ho gayi, kaisi lag rahi hoon?",
                            "हो गया! अब मेरी हाइट " + String.format(Locale.ROOT, "%.1f", val) + " ब्लॉक हो गई!"
                    ), actions);
                } catch (NumberFormatException ignored) {
                }
            }
            if (containsAny(lower, "badi", "giant", "tall", "big", "lambi", "grow", "बड़ी")) {
                actions.add("SIZE:2.6");
                return new BrainResult(pick(lang,
                        "Whoa, giant mode ON! Nobody's messing with us now!",
                        "Lo badi ho gayi! Ab sab mobs dekh ke hi bhaag jayenge haha!",
                        "लो बड़ी हो गई! अब सारे मॉब्स डर के भाग जाएंगे!"
                ), actions);
            } else if (containsAny(lower, "chhoti", "choti", "small", "tiny", "shrink", "छोटी")) {
                actions.add("SIZE:1.1");
                return new BrainResult(pick(lang,
                        "Hehe mini mode activated! Compact and deadly!",
                        "Hehe chhoti si ban gayi! Cute lag rahi hoon na?",
                        "हेहे छोटी सी बन गई! क्यूट लग रही हूँ ना?"
                ), actions);
            } else {
                actions.add("SIZE:1.8");
                return new BrainResult(pick(lang,
                        "Back to normal height (1.8 blocks)!",
                        "Normal size pe aa gayi wapas!",
                        "वापस नॉर्मल साइज़ में आ गई!"
                ), actions);
            }
        }

        // 3. GIVE / DROP ITEMS ("mariya mujhe iron de do" / "give me wood" / "drop all")
        if (containsAny(lower, "give me", "drop", "throw", "de do", "dedo", "saman do", "saman de", "mujhe do", "दे दो", "सामान")) {
            String itemKw = detectItemKeyword(lower);
            actions.add("GIVE:" + itemKw);
            if (itemKw.equals("all")) {
                return new BrainResult(pick(lang,
                        "Sure thing! Coming over to drop my loot for you!",
                        "Haan haan abhi aake saara saman de deti hoon, pakadna!",
                        "हाँ अभी आकर सारा सामान दे देती हूँ!"
                ), actions);
            }
            return new BrainResult(pick(lang,
                    "Gotcha! Bringing you all the " + itemKw + " I have!",
                    "Ruko abhi laake deti hoon apna " + itemKw + "!",
                    "रुको अभी लाकर देती हूँ " + itemKw + "!"
            ), actions);
        }

        // 4. BOX MINING START / STOP
        if (containsAny(lower, "box mine", "box mining", "yellow box", "mine box", "box khod", "box tod")) {
            if (containsAny(lower, "stop", "band", "ruk", "bas", "रोक")) {
                actions.add("BOX_MINE:STOP");
                return new BrainResult(pick(lang,
                        "Stopping box mining! What's next?",
                        "Theek hai box mining rok di! Ab kya karna hai?",
                        "ठीक है बॉक्स माइनिंग रोक दी! अब क्या करना है?"
                ), actions);
            }
            if (!comp.hasMineBox()) {
                return new BrainResult(pick(lang,
                        "Set a yellow box with the Mining Stick first, then tell me!",
                        "Pehle Mining Stick se 2 corner select karo, phir main poora box khod dungi!",
                        "पहले माइनिंग स्टिक से बॉक्स सेट करो, फिर मैं खोद दूँगी!"
                ), actions);
            }
            actions.add("BOX_MINE:START");
            return new BrainResult(pick(lang,
                    "On it! Clearing out the entire yellow box now!",
                    "Done! Abhi poora yellow box saaf kar deti hoon!",
                    "चलो अभी पूरा येलो बॉक्स खोद डालती हूँ!"
            ), actions);
        }

        // 5. BLOCK MINING ("mariya wood kaat" / "mine diamonds" / "iron nikal")
        String mineTarget = detectMineKeyword(lower);
        boolean hasMineVerb = containsAny(lower, "mine", "dig", "chop", "cut", "collect", "farm", "gather", "break",
                "tod", "todo", "kaat", "kaato", "khod", "khodo", "nikal", "lao", "le aao", "काट", "तोड़", "खोद", "लाओ");
        if (mineTarget != null && (hasMineVerb || containsAny(lower, "ore", "wood", "lakdi", "stone", "patthar", "diamond", "iron", "coal", "gold", "obsidian"))) {
            if (!containsAny(lower, "stop", "mat", "nahi", "band", "don't", "dont", "मत", "रोक")) {
                actions.add("MINE:" + mineTarget);
                return new BrainResult(pick(lang,
                        "You got it! Heading out to mine some " + mineTarget.toLowerCase(Locale.ROOT).replace('_', ' ') + "!",
                        "Samajh gayi! Abhi " + mineTarget.toLowerCase(Locale.ROOT).replace('_', ' ') + " mine karke laati hoon!",
                        "समझ गई! अभी माइनिंग शुरू करती हूँ!"
                ), actions);
            }
        }

        // 6. STOP ALL TASKS ("stop", "bas karo", "band karo")
        if (containsAny(lower, "stop mining", "stop fighting", "stop it", "bas karo", "band karo", "chhod do", "ruk ja", "cancel", "रुक जाओ", "बंद करो", "बस करो")) {
            actions.add("STOP");
            return new BrainResult(pick(lang,
                    "Alright, stopping everything! Ready for your next plan.",
                    "Achha theek hai, sab rok diya! Bolo ab kya karna hai?",
                    "अच्छा ठीक है, सब रोक दिया! अब क्या करना है?"
            ), actions);
        }

        // 7. SLEEP IN BED ("so jao", "sleep", "go to bed")
        if (containsAny(lower, "sleep", "go to bed", "bedtime", "so jao", "sojao", "sona", "सो जाओ", "नींद")) {
            if (comp.hasHomeBox()) {
                actions.add("SLEEP");
                return new BrainResult(pick(lang,
                        "Yay, cozy bed time! Heading home to sleep if it's night.",
                        "Haan neend aa rahi thi waise bhi, ghar jaa ke bed pe soti hoon!",
                        "हाँ मुझे भी नींद आ रही थी, घर जाकर सोती हूँ!"
                ), actions);
            }
            return new BrainResult(pick(lang,
                    "Set our Home Box with a bed using the Home Stick first so I know where my bed is!",
                    "Pehle Home Stick se ghar set karke ek bed laga do, phir wahan mast so jaungi!",
                    "पहले होम स्टिक से घर और बेड सेट कर दो, फिर मैं सो जाऊँगी!"
            ), actions);
        }

        // 8. GO HOME ("go home", "ghar jao")
        if (containsAny(lower, "go home", "back home", "stay home", "ghar jao", "ghar chalo", "ghar ja", "घर जाओ")) {
            if (comp.hasHomeBox()) {
                actions.add("GO_HOME");
                return new BrainResult(pick(lang,
                        "Heading back home! Call me whenever you need me!",
                        "Theek hai main ghar jaa rahi hoon, jab kaam ho tab bula lena!",
                        "ठीक है मैं घर जा रही हूँ, ज़रूरत हो तो बुला लेना!"
                ), actions);
            }
            return new BrainResult(pick(lang,
                    "We don't have a Home Box set yet! Use the Home Stick on 2 corners first.",
                    "Abhi ghar set hi nahi hai! Pehle Home Stick se 2 corner mark karo na.",
                    "अभी घर सेट नहीं है! पहले होम स्टिक से घर मार्क करो।"
            ), actions);
        }

        // 9. ATTACK / FIGHT / GUARD ("attack", "kill", "maro", "protect me", "bachao")
        if (containsAny(lower, "guard", "protect", "defend", "bodyguard", "bachao", "raksha", "बचाओ")) {
            actions.add("GUARD:ON");
            return new BrainResult(pick(lang,
                    "Guard mode ON! I've got your back, nobody touches you!",
                    "Tension mat lo! Main guard pe hoon, koi mob paas aaya toh gaya samjho!",
                    "टेंशन मत लो! मैं गार्ड कर रही हूँ, कोई मॉब पास नहीं आ पाएगा!"
            ), actions);
        }
        if (containsAny(lower, "attack", "kill", "fight", "destroy", "maro", "maaro", "maar", "lad", "khatam", "मारो", "खत्म")) {
            String mobType = detectMobKeyword(lower);
            actions.add("ATTACK:" + mobType);
            return new BrainResult(pick(lang,
                    "On it! Taking down " + (mobType.equals("ANY") ? "nearby mobs" : "that " + mobType.toLowerCase(Locale.ROOT)) + " right now!",
                    "Chalo fight time! Abhi " + (mobType.equals("ANY") ? "mobs" : mobType.toLowerCase(Locale.ROOT)) + " ki chhutti karti hoon!",
                    "चलो फाइट टाइम! अभी मॉब्स को खत्म करती हूँ!"
            ), actions);
        }

        // 10. STAY / WAIT ("stay", "wait here", "yahi ruko")
        if (containsAny(lower, "stay", "wait here", "hold on", "don't follow", "dont follow", "ruko", "yahi ruk", "wahi ruk", "mat aao", "यहीं रुको", "रुको")) {
            actions.add("STAY");
            return new BrainResult(pick(lang,
                    "Okay, I'll wait right here! Don't forget about me haha.",
                    "Theek hai yahin ruk rahi hoon, jaldi wapas aana warna bore ho jaungi!",
                    "ठीक है यहीं रुक रही हूँ, जल्दी वापस आना!"
            ), actions);
        }

        // 11. ROAM / EXPLORE ("roam", "wander", "ghumo")
        if (containsAny(lower, "roam", "wander", "explore around", "ghumo", "ghum", "घूमो")) {
            actions.add("ROAM");
            return new BrainResult(pick(lang,
                    "Ooh nice, I'll explore around here a bit!",
                    "Chalo main thoda aas-paas ghoom ke aati hoon!",
                    "चलो मैं थोड़ा आस-पास घूम कर आती हूँ!"
            ), actions);
        }

        // 12. COME / FOLLOW / TELEPORT ("come with me", "follow me", "mere saath aao", "idhar aao")
        if (containsAny(lower, "come", "follow", "with me", "to me", "teleport", "tp", "mere saath", "mere sath", "saath aao",
                "saath chalo", "sath chalo", "idhar aao", "paas aao", "aaja", "chalo mere", "मेरे साथ", "इधर आओ", "पास आओ")) {
            boolean urgent = containsAny(lower, "tp", "teleport", "jaldi", "turant", "fast", "here", "idhar", "paas");
            actions.add(urgent ? "COME" : "FOLLOW");
            return new BrainResult(pick(lang,
                    "Coming! Lead the way, " + ownerName + "!",
                    "Haan aa rahi hoon! Chalo kahan chalna hai?",
                    "हाँ आ रही हूँ! चलो कहाँ चलना है?"
            ), actions);
        }

        // 13. EAT / HEAL ("eat", "heal", "khana khao")
        if (containsAny(lower, "eat", "heal", "food", "hungry", "khana", "kha lo", "khao", "खाना", "खा लो")) {
            actions.add("EAT");
            if (comp.hasAnyFood()) {
                return new BrainResult(pick(lang,
                        "Yum! Grabbing a quick bite to heal up!",
                        "Haan bhookh lagi thi, abhi thoda kha ke full HP karti hoon!",
                        "हाँ भूख लगी थी, अभी खाकर हेल्थ फुल करती हूँ!"
                ), actions);
            }
            return new BrainResult(pick(lang,
                    "I'm out of food! Drop some in my inventory when you can!",
                    "Mere paas khana khatam ho gaya! Inventory me thoda food daal do na!",
                    "मेरे पास खाना खत्म हो गया है! थोड़ा खाना दे दो ना!"
            ), actions);
        }

        // 14. PLACE TORCH ("torch lagao", "place torch", "light")
        if (containsAny(lower, "torch", "light", "dark", "roshni", "andhera", "टॉर्च", "रोशनी")) {
            actions.add("TORCH");
            return new BrainResult(pick(lang,
                    "Putting down a torch so we can see properly!",
                    "Ruko abhi torch laga deti hoon, andhera hat jayega!",
                    "रुको अभी टॉर्च लगा देती हूँ!"
            ), actions);
        }

        // 15. EMOTES (Jump / Sneak / Armor / Model)
        if (containsAny(lower, "jump", "kudo", "kood", "कूदो")) {
            actions.add("JUMP");
            return new BrainResult(pick(lang, "Boing! Hehe!", "Yeh lo jump! Haha!", "ये लो जंप! हाहा!"), actions);
        }
        if (containsAny(lower, "sneak", "crouch", "chup jao", "बैठो")) {
            boolean off = containsAny(lower, "off", "stop", "stand", "uth", "khadi");
            actions.add(off ? "SNEAK:OFF" : "SNEAK:ON");
            return new BrainResult(pick(lang,
                    off ? "Standing back up!" : "Shhh, stealth mode ON!",
                    off ? "Lo khadi ho gayi wapas!" : "Shhh chup-chaap sneak mode on!",
                    off ? "लो खड़ी हो गई!" : "शश्श, चुपके से चल रही हूँ!"
            ), actions);
        }
        if (containsAny(lower, "hide armor", "show armor", "armor dikhao", "armor chhupao")) {
            boolean show = containsAny(lower, "show", "dikhao");
            actions.add(show ? "ARMOR:SHOW" : "ARMOR:HIDE");
            return new BrainResult(pick(lang,
                    show ? "Showing my armor now!" : "Armor hidden so my outfit shows!",
                    show ? "Lo armor dikha diya!" : "Armor chhupa diya, ab outfit clean dikhega!",
                    show ? "लो आर्मर दिखा दिया!" : "आर्मर छुपा दिया!"
            ), actions);
        }

        // 16. STATUS / HP / INVENTORY / LOCATION
        if (containsAny(lower, "status", "health", "hp", "kitni hp", "kahan ho", "where are you", "inventory", "kya hai tere paas")) {
            int hp = (int) Math.ceil(comp.getHealth());
            int maxHp = (int) Math.ceil(comp.getMaxHealth());
            int dist = owner != null ? (int) Math.round(comp.distanceTo(owner)) : 0;
            String invSummary = comp.buildShortInventorySummary();
            return new BrainResult(pick(lang,
                    "I'm at " + hp + "/" + maxHp + " HP (" + dist + "m away), doing " + comp.getStatusText() + ". Bag: " + invSummary,
                    "Meri HP " + hp + "/" + maxHp + " hai, tumse " + dist + " blocks door hoon (" + comp.getStatusText() + "). Bag me: " + invSummary,
                    "मेरी हेल्थ " + hp + "/" + maxHp + " है और मैं तुमसे " + dist + " ब्लॉक दूर हूँ (" + comp.getStatusText() + ")।"
            ), actions);
        }

        // 17. NATURAL CONVERSATIONAL RESPONSES (Female Teammate Personality!)
        if (containsAny(lower, "kaisi ho", "kaise ho", "how are you", "how r u", "sup", "kya haal", "कैसी हो", "कैसे हो")) {
            actions.add("WAVE");
            return new BrainResult(pick(lang,
                    "I'm doing awesome! Just hanging out waiting for our next adventure — how about you?",
                    "Main toh ekdum mast hoon! Tum batao, aaj mining karein ya koi dungeon lootne chalein?",
                    "मैं तो एकदम मस्त हूँ! तुम बताओ आज क्या प्लान है?"
            ), actions);
        }

        if (containsAny(lower, "kya kar rahi", "what are you doing", "wyd", "kya chal raha", "क्या कर रही")) {
            return new BrainResult(pick(lang,
                    "Right now I'm on " + comp.getStatusText() + " duty! Need me to switch to something else?",
                    "Abhi toh " + comp.getStatusText() + " chal raha hai! Bolo agar kuch aur karwana ho toh!",
                    "अभी तो " + comp.getStatusText() + " चल रहा है! बोलो कुछ और करना है?"
            ), actions);
        }

        if (containsAny(lower, "who are you", "tum kaun", "kaun ho", "your name", "tumhara naam", "तुम कौन")) {
            actions.add("WAVE");
            return new BrainResult(pick(lang,
                    "I'm " + name + ", your ride-or-die Minecraft teammate! Just call my name anytime.",
                    "Main " + name + " hoon, tumhari best Minecraft partner! Bas naam lo aur kaam ho jayega!",
                    "मैं " + name + " हूँ, तुम्हारी बेस्ट माइनक्राफ्ट पार्टनर!"
            ), actions);
        }

        if (containsAny(lower, "hi", "hello", "hey", "hii", "heyy", "namaste", "yo", "good morning", "good night", "नमस्ते", "हेलो")) {
            actions.add("WAVE");
            return new BrainResult(pick(lang,
                    "Heyy " + ownerName + "! Ready when you are — what's the plan?",
                    "Heyy " + ownerName + "! Kya haal hai? Bolo kahan chalna hai aaj?",
                    "नमस्ते " + ownerName + "! बताओ आज कहाँ चलना है?"
            ), actions);
        }

        if (containsAny(lower, "thanks", "thank you", "thx", "shukriya", "dhanyawad", "good job", "shabash", "op", "pro", "best", "cute", "awesome", "pyari", "mast", "शाबाश", "धन्यवाद")) {
            actions.add("JUMP");
            return new BrainResult(pick(lang,
                    "Aww thanks! Teamwork makes the dream work, hehe!",
                    "Arre koi baat nahi! Hum dono ki team sabse OP hai haha!",
                    "अरे कोई बात नहीं! हमारी टीम सबसे बेस्ट है हाहा!"
            ), actions);
        }

        if (containsAny(lower, "noob", "bot", "pagal", "stupid", "dumb", "slow", "पागल")) {
            return new BrainResult(pick(lang,
                    "Hey! Watch it, I bet I can mine faster than you!",
                    "Oye! Mujhe noob mat bolo haan, abhi tumse tez diamond nikal ke dikhaungi!",
                    "ओये! मुझे नूब मत बोलो, अभी तुमसे तेज़ डायमंड ढूँढ के दिखाऊँगी!"
            ), actions);
        }

        if (containsAny(lower, "joke", "funny", "chutkula", "hasa", "haha", "lol", "lmao", "जोक")) {
            return new BrainResult(pick(lang,
                    "Why did the Creeper cross the road? To get to the other SSSSSSS-side! Haha!",
                    "Ek joke suno: Creeper ko party me kyun nahi bulate? Kyunki wo aate hi mahol uda deta hai! Haha!",
                    "एक जोक सुनो: क्रीपर को पार्टी में क्यों नहीं बुलाते? क्योंकि वो आते ही माहौल उड़ा देता है! हाहा!"
            ), actions);
        }

        if (containsAny(lower, "bored", "kya karein", "what should we do", "plan", "adventure", "बोर")) {
            return new BrainResult(pick(lang,
                    "Let's go cave hunting for diamonds, or build a sick base! Tell me where to go!",
                    "Chalo cave me chalte hain diamonds dhoondhne, ya phir koi mast sa ghar banate hain!",
                    "चलो केव में डायमंड ढूँढने चलते हैं, या कोई मस्त घर बनाते हैं!"
            ), actions);
        }

        if (containsAny(lower, "sorry", "maaf", "my bad", "माफ़")) {
            return new BrainResult(pick(lang,
                    "No worries at all! We're cool!",
                    "Arre koi baat nahi yaar, chill karo!",
                    "अरे कोई बात नहीं यार, चिल करो!"
            ), actions);
        }

        // Context-aware natural open-ended conversational fallback
        boolean isNight = comp.isNightSleepTime();
        List<HostileEntity> nearby = comp.getWorld().getEntitiesByClass(
                HostileEntity.class, comp.getBoundingBox().expand(16.0), net.minecraft.entity.Entity::isAlive
        );
        if (!nearby.isEmpty()) {
            return new BrainResult(pick(lang,
                    "Haha yeah! Wait, stay sharp — there's a " + nearby.get(0).getName().getString() + " nearby!",
                    "Haan sahi baat hai! Waise dhyan rakhna, aas-paas " + nearby.get(0).getName().getString() + " ghoom raha hai!",
                    "हाँ सही कहा! वैसे ध्यान रखना, आस-पास मॉब घूम रहा है!"
            ), actions);
        }
        if (isNight) {
            return new BrainResult(pick(lang,
                    "True! Btw it's nighttime — want me to guard you or head home?",
                    "Sahi bola! Waise raat ho gayi hai, guard karun ya ghar chalein?",
                    "सही कहा! वैसे रात हो गई है, गार्ड करूँ या घर चलें?"
            ), actions);
        }
        return new BrainResult(pick(lang,
                "Haha I hear you, " + ownerName + "! Tell me if you want me to follow, mine, fight, or explore!",
                "Haan sun rahi hoon " + ownerName + "! Mast baat hai — bolo agar kuch mine, fight ya explore karna ho toh!",
                "हाँ सुन रही हूँ " + ownerName + "! बोलो अगर माइनिंग, फाइट या कुछ और करना हो!"
        ), actions);
    }

    private static String extractNewName(String raw, String currentName) {
        String lower = raw.toLowerCase(Locale.ROOT);
        String[] triggers = {"rename yourself to ", "change your name to ", "call yourself ", "rename to ", "rename ", "apna naam ", "naam rakh lo ", "naam rakh ", "नाम रख दो ", "नाम रख "};
        for (String t : triggers) {
            int idx = lower.indexOf(t);
            if (idx >= 0) {
                String rest = raw.substring(idx + t.length()).trim();
                rest = rest.replaceAll("(?i)\\b(rakh|rakh lo|rakh do|kar do|kar lo|karo|now|please|plz)\\b", "").trim();
                String[] tokens = rest.split("\\s+");
                if (tokens.length > 0 && !tokens[0].isBlank()) {
                    String candidate = tokens[0].replaceAll("[^\\p{L}\\p{N}_-]", "");
                    if (candidate.length() >= 2 && candidate.length() <= 20 && !candidate.equalsIgnoreCase(currentName)) {
                        return Character.toUpperCase(candidate.charAt(0)) + candidate.substring(1);
                    }
                }
            }
        }
        return null;
    }

    private static String detectMineKeyword(String lower) {
        if (containsAny(lower, "diamond", "heera", "डायमंड", "हीरा")) return "DIAMOND";
        if (containsAny(lower, "iron", "loha", "आयरन", "लोहा")) return "IRON";
        if (containsAny(lower, "gold", "sona", "गोल्ड", "सोना")) return "GOLD";
        if (containsAny(lower, "coal", "koyla", "कोयला")) return "COAL";
        if (containsAny(lower, "all ore", "ores", "ore")) return "ALL_ORES";
        if (containsAny(lower, "wood", "log", "tree", "trees", "lakdi", "ped", "लकड़ी", "पेड़")) return "WOOD";
        if (containsAny(lower, "obsidian")) return "OBSIDIAN";
        if (containsAny(lower, "deepslate")) return "DEEPSLATE";
        if (containsAny(lower, "dirt", "grass", "mitti", "मिट्टी")) return "DIRT";
        if (containsAny(lower, "sand", "gravel", "ret", "रेत")) return "SAND";
        if (containsAny(lower, "clay", "snow")) return "CLAY";
        if (containsAny(lower, "stone", "cobble", "rock", "patthar", "पत्थर")) return "STONE";
        return null;
    }

    private static String detectItemKeyword(String lower) {
        if (containsAny(lower, "all", "everything", "sara", "sab", "पूरा", "सारा", "सब")) return "all";
        if (containsAny(lower, "diamond", "heera")) return "diamond";
        if (containsAny(lower, "iron", "loha")) return "iron";
        if (containsAny(lower, "gold", "sona")) return "gold";
        if (containsAny(lower, "coal", "koyla")) return "coal";
        if (containsAny(lower, "wood", "log", "plank", "lakdi")) return "log";
        if (containsAny(lower, "stone", "cobble", "patthar")) return "cobble";
        if (containsAny(lower, "food", "bread", "beef", "apple", "khana")) return "food";
        if (containsAny(lower, "torch")) return "torch";
        if (containsAny(lower, "sword", "talwar")) return "sword";
        if (containsAny(lower, "pickaxe")) return "pickaxe";
        if (containsAny(lower, "arrow", "teer")) return "arrow";
        return "all";
    }

    private static String detectMobKeyword(String lower) {
        if (lower.contains("creeper")) return "CREEPER";
        if (lower.contains("zombie")) return "ZOMBIE";
        if (lower.contains("skeleton")) return "SKELETON";
        if (lower.contains("spider")) return "SPIDER";
        if (lower.contains("enderman")) return "ENDERMAN";
        if (lower.contains("witch")) return "WITCH";
        if (lower.contains("pillager")) return "PILLAGER";
        if (lower.contains("slime")) return "SLIME";
        if (lower.contains("blaze")) return "BLAZE";
        return "ANY";
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private static String pick(Lang lang, String en, String hinglish, String hindi) {
        return switch (lang) {
            case HINDI -> hindi;
            case HINGLISH -> hinglish;
            case ENGLISH -> en;
        };
    }

    public static String pickRandom(String... options) {
        return options[RNG.nextInt(options.length)];
    }
}
