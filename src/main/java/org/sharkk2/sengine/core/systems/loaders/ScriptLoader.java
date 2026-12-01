package org.sharkk2.sengine.core.systems.loaders;

import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.Helpers;
import org.sharkk2.sengine.core.systems.lua.LuaScript;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class ScriptLoader {
    private final Map<String, LuaScript> luaCache = new HashMap<>();

    ScriptLoader() {}

    /**Used when a lua script with the given name was already loaded and cached*/
    public LuaScript loadLuaScript(String name) {
        if (luaCache.containsKey(name)) return luaCache.get(name);
        return null;
    }

    public LuaScript loadLuaScript(String path, String name, boolean nocache) {
        if (luaCache.containsKey(name) && !nocache) return luaCache.get(name);
        if (!path.endsWith(".lua")) {
            Logger.error("Invalid Lua file: " + path);
            return null;
        }

        String source = Helpers.readFile(path, false);
        if (source == null) return null;

        if (!Helpers.validateLua(source)) {
            Logger.error("Failed to load Lua script (" + path + "): failed to compile");
            return null;
        }

        Path realPath = Helpers.resolveClasspathFile(path);
        LuaScript script = new LuaScript(source, name, realPath != null ? realPath.toString():path);
        if (!nocache) luaCache.put(name, script);
        return script;
    }

    public LuaScript loadLuaScript(String name, String path) {
        return loadLuaScript(path, name, false);
    }

    public void clearCache() {
        luaCache.clear();
    }
}
