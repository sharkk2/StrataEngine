

<h1 align="center">StrataEngine</h1>
<p align="center">A feature-rich game engine written in Java, built on OpenGL 4.3.</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/sharkk2/StrataEngine" />
  <img src="https://img.shields.io/badge/Java-23+-orange" />
  <img src="https://img.shields.io/badge/OpenGL-4.3-blue" />
  <img src="https://img.shields.io/github/license/sharkk2/StrataEngine" />
</p>

## Preview

![prev1](prev.jpg)

![prev2](prev2.jpg)

![prev3](prev3.png)

## Features

- Advanced scene editor
- Directional audio system
- Collisions and raycasting
- Versatile asset loading
- 10+ Primitive shapes
- Input system (with gamepad support)
- Skeletal animations
- Multi-threading
- Lua scripting
- Utility helpers

## Renderer

**Lighting & shadows**: PBR, cascaded and cubemap shadow mapping, volumetric raymarched lighting

**Screen-space effects**: SSAO, SSR, depth of field, FXAA

**Post-processing**: physically-based bloom, tonemapping, color grading

**Architecture**: hybrid indirect/forward, multi-pass, instanced rendering




## Getting started

**Requirements:** 
- Java 23+
- an AMD or NVIDIA GPU (a GTX 1050 or higher is recommended)

### 1. Add the engine

Download the latest jar from [Releases](https://github.com/USER/StrataEngine/releases), then:

**Maven**

Install the jar locally (once):

```bash
mvn install:install-file -Dfile=StrataEngine-VERSION.jar \
  -DgroupId=org.sharkk2 -DartifactId=StrataEngine \
  -Dversion=VERSION -Dpackaging=jar
```

Then add it to your `pom.xml`:

```xml
<dependency>
    <groupId>org.sharkk2</groupId>
    <artifactId>StrataEngine</artifactId>
    <version>VERSION</version>
</dependency>
```

**Gradle**

Put the jar in a `libs/` folder, then add this to `build.gradle`:

```groovy
dependencies {
    implementation files('libs/StrataEngine-VERSION.jar')
}
```

### 2. Create two files

`Game.java`
```java
package org.a.b.c;

import org.sharkk2.sengine.Engine;

public class Game extends Engine {
    public static void main(String[] args) {
        Game game = new Game();
        game.initialize(1920, 1080, null, false); // window size, monitor, editor mode
        game.start();
    }

    @Override
    public void onInit() {
        getSceneManager().setActiveScene(new MainScene(this, "our cool scene"));
    }
}
```

`MainScene.java`
```java
package org.a.b.c;

import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.core.classes.*;

public class MainScene extends Scene {
    public MainScene(Engine engine, String name) {
        super(engine, name);
    }

    @Override // called after the scene is prepared
    protected void onLoad() {
        GameObject cube = new GameObject(engine);
        cube.attachComponent(engine.getAssetService().primitives.cube());
        addObject(cube);
    }

    @Override // called every frame
    protected void onTick() {}

    @Override // called when the scene closes
    protected void onDestroy() {}
}
```



### Built with:
 JOML · Dear ImGui · Assimp · LuaJ
 



> This engine is still in development and is currently maintained by a single person as a hobby project, updates may be slow.
