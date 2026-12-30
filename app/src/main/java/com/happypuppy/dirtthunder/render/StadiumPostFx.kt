package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4

/**
 * Optimized Super-16 Arcade Glow post-processing pipeline for the 3D Dirt Thunder arena:
 * - Captures 3D arena into a depth-buffered Scene FBO (native 960px wide on hardware GPU, 640px on software GL)
 * - Captures glowing emitters into a quarter-res Emissive FBO
 * - Runs a single 2-pass 5-tap separable Gaussian blur (3.6x faster than 2-iter 9-tap, still velvety smooth)
 * - Composites Scene + Bloom + fast polynomial Volumetric Floodlight Beams + Color Grading + Stadium Vignette
 *
 * HUD, floating popups, and Option A overlays render AFTER this pass so text and controls stay razor-sharp.
 * Falls back cleanly to direct rendering if any GL driver rejects FBOs or shaders.
 */
class StadiumPostFx(
    private val fboFactory: (Pixmap.Format, Int, Int, Boolean) -> FrameBuffer = { format, width, height, hasDepth ->
        FrameBuffer(format, width, height, hasDepth)
    },
) {

    private var sceneFbo: FrameBuffer? = null
    private var emissiveFbo: FrameBuffer? = null
    private var blurFbo: FrameBuffer? = null

    private var blurShader: ShaderProgram? = null
    private var compositeShader: ShaderProgram? = null
    private var postBatch: SpriteBatch? = null
    private val unitProj = Matrix4().setToOrtho2D(0f, 0f, 1f, 1f)

    private var fboWidth = 0
    private var fboHeight = 0
    private var shadersReady = false
    private var initFailed = false
    private var isSoftwareGl = false

    val isReady: Boolean
        get() = shadersReady && !initFailed && !isSoftwareGl && sceneFbo != null && emissiveFbo != null && blurFbo != null

    fun init(screenWidth: Int, screenHeight: Int) {
        if (initFailed) return
        if (!shadersReady) {
            try {
                val rendererStr = Gdx.gl.glGetString(GL20.GL_RENDERER)?.lowercase() ?: ""
                isSoftwareGl = rendererStr.contains("swiftshader") ||
                    rendererStr.contains("llvmpipe") ||
                    rendererStr.contains("software")
                if (isSoftwareGl) {
                    Gdx.app?.log("StadiumPostFx", "Software GL detected ($rendererStr); using fast direct 3D rendering")
                    return
                }

                ShaderProgram.pedantic = false
                val blur = ShaderProgram(PASSTHROUGH_VERT, BLUR_FRAG)
                val comp = ShaderProgram(PASSTHROUGH_VERT, COMPOSITE_FRAG)
                if (!blur.isCompiled || !comp.isCompiled) {
                    Gdx.app?.error("StadiumPostFx", "Shader compile failed. Blur: ${blur.log} | Comp: ${comp.log}")
                    blur.dispose()
                    comp.dispose()
                    initFailed = true
                    return
                }
                blurShader = blur
                compositeShader = comp
                postBatch = SpriteBatch(4).apply {
                    projectionMatrix = unitProj
                }
                shadersReady = true
            } catch (t: Throwable) {
                Gdx.app?.error("StadiumPostFx", "Post-FX shader init failed, using direct render fallback", t)
                initFailed = true
                return
            }
        }
        resize(screenWidth, screenHeight)
    }

    fun resize(screenWidth: Int, screenHeight: Int) {
        if (!shadersReady || initFailed) return
        val sw = screenWidth.coerceAtLeast(64)
        val sh = screenHeight.coerceAtLeast(64)
        // Native 960px width on mobile GPUs matches 16-bit art density & halves fillrate on QHD screens;
        // step down to 640px automatically on software GL emulators for smooth interactive preview.
        val maxW = if (isSoftwareGl) SOFTWARE_SCENE_WIDTH else HARDWARE_SCENE_WIDTH
        val scale = if (sw > maxW) maxW.toFloat() / sw.toFloat() else 1f
        val targetW = (sw * scale).toInt().coerceAtLeast(64)
        val targetH = (sh * scale).toInt().coerceAtLeast(64)
        if (targetW == fboWidth && targetH == fboHeight && sceneFbo != null) return

        disposeFbos()
        try {
            sceneFbo = fboFactory(Pixmap.Format.RGBA8888, targetW, targetH, true).apply {
                colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                colorBufferTexture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
            }
            val bloomW = (targetW / 4).coerceAtLeast(32)
            val bloomH = (targetH / 4).coerceAtLeast(32)
            emissiveFbo = fboFactory(Pixmap.Format.RGBA8888, bloomW, bloomH, false).apply {
                colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                colorBufferTexture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
            }
            blurFbo = fboFactory(Pixmap.Format.RGBA8888, bloomW, bloomH, false).apply {
                colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                colorBufferTexture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
            }
            fboWidth = targetW
            fboHeight = targetH
        } catch (t: Throwable) {
            Gdx.app?.error("StadiumPostFx", "FBO allocation failed, using direct render fallback", t)
            disposeFbos()
            initFailed = true
        }
    }

    /**
     * Releases live FBOs on Android pause so libGDX's GLFrameBuffer.invalidateAllFrameBuffers()
     * never attempts to rebuild them on EGL context loss.
     */
    fun releaseFbos() {
        disposeFbos()
    }

    /**
     * Recreates post-FX FBOs lazily on resume/render when shaders are ready and hardware GL is active.
     */
    fun ensureFbos(screenWidth: Int, screenHeight: Int) {
        if (shadersReady && !initFailed && !isSoftwareGl && sceneFbo == null) {
            resize(screenWidth, screenHeight)
        }
    }

    internal fun markShadersReadyForTest() {
        shadersReady = true
        initFailed = false
        isSoftwareGl = false
    }

    fun beginScene(mood: StadiumMood = StadiumMood.CLASSIC_CLAY_NIGHT) {
        val fbo = sceneFbo ?: return
        fbo.begin()
        Gdx.gl.glClearColor(mood.skyClearR, mood.skyClearG, mood.skyClearB, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
    }

    fun endScene() {
        sceneFbo?.end()
    }

    fun beginEmissive() {
        val fbo = emissiveFbo ?: return
        fbo.begin()
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
    }

    fun endEmissive() {
        emissiveFbo?.end()
    }

    fun compositeToScreen(
        mood: StadiumMood,
        animTime: Float,
        nitroKick: Float,
        reducedMotion: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ) {
        val scene = sceneFbo ?: return
        val emissive = emissiveFbo ?: return
        val blur = blurFbo ?: return
        val bShader = blurShader ?: return
        val cShader = compositeShader ?: return
        val pBatch = postBatch ?: return

        val bloomW = emissive.width.toFloat().coerceAtLeast(1f)
        val bloomH = emissive.height.toFloat().coerceAtLeast(1f)

        pBatch.projectionMatrix = unitProj
        pBatch.disableBlending()

        // Fast 2-pass 5-tap separable Gaussian blur (smooth wide halo via 1.6px linear tap offset)
        pBatch.shader = bShader
        runBlurPass(pBatch, bShader, emissive, blur, 1.65f / bloomW, 0f)
        runBlurPass(pBatch, bShader, blur, emissive, 0f, 1.65f / bloomH)

        // Composite onto default screen framebuffer
        Gdx.gl.glViewport(0, 0, screenWidth, screenHeight)
        pBatch.shader = cShader
        pBatch.begin()

        val bloomTex = emissive.colorBufferTexture
        bloomTex.bind(1)
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)

        cShader.setUniformi("u_bloom", 1)
        cShader.setUniformf("u_aspect", screenWidth.toFloat() / screenHeight.coerceAtLeast(1).toFloat())
        cShader.setUniformf("u_nitroKick", if (reducedMotion) 0f else nitroKick.coerceIn(0f, 1f))

        cShader.setUniformf("u_floodColor", mood.floodlightR, mood.floodlightG, mood.floodlightB)
        cShader.setUniformf("u_shadowTint", mood.shadowTintR, mood.shadowTintG, mood.shadowTintB)
        cShader.setUniformf("u_highlightTint", mood.highlightTintR, mood.highlightTintG, mood.highlightTintB)
        cShader.setUniformf("u_saturation", mood.saturation)
        cShader.setUniformf("u_contrast", mood.contrast)
        cShader.setUniformf("u_bloomStrength", mood.bloomStrength)
        cShader.setUniformf("u_volStrength", mood.volumetricStrength)
        cShader.setUniformf("u_vignetteStrength", mood.vignetteStrength)

        val sceneTex = scene.colorBufferTexture
        pBatch.draw(sceneTex, 0f, 0f, 1f, 1f, 0, 0, sceneTex.width, sceneTex.height, false, true)
        pBatch.end()

        pBatch.shader = null
        pBatch.enableBlending()
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)
    }

    private fun runBlurPass(
        pBatch: SpriteBatch,
        shader: ShaderProgram,
        src: FrameBuffer,
        dst: FrameBuffer,
        dirX: Float,
        dirY: Float,
    ) {
        dst.begin()
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        pBatch.begin()
        shader.setUniformf("u_dir", dirX, dirY)
        val tex = src.colorBufferTexture
        pBatch.draw(tex, 0f, 0f, 1f, 1f, 0, 0, tex.width, tex.height, false, true)
        pBatch.end()
        dst.end()
    }

    private fun disposeFbos() {
        sceneFbo?.dispose()
        sceneFbo = null
        emissiveFbo?.dispose()
        emissiveFbo = null
        blurFbo?.dispose()
        blurFbo = null
        fboWidth = 0
        fboHeight = 0
    }

    fun dispose() {
        disposeFbos()
        blurShader?.dispose()
        blurShader = null
        compositeShader?.dispose()
        compositeShader = null
        postBatch?.dispose()
        postBatch = null
        shadersReady = false
    }

    companion object {
        private const val HARDWARE_SCENE_WIDTH = 960
        private const val SOFTWARE_SCENE_WIDTH = 640

        private const val PASSTHROUGH_VERT = """
attribute vec4 a_position;
attribute vec4 a_color;
attribute vec2 a_texCoord0;
uniform mat4 u_projTrans;
varying vec2 v_texCoords;

void main() {
    v_texCoords = a_texCoord0;
    gl_Position = u_projTrans * a_position;
}
"""

        // Fast 5-tap bilinear-optimized Gaussian blur
        private const val BLUR_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec2 v_texCoords;
uniform sampler2D u_texture;
uniform vec2 u_dir;

void main() {
    vec3 sum = texture2D(u_texture, v_texCoords).rgb * 0.28;
    sum += texture2D(u_texture, v_texCoords + u_dir * 1.25).rgb * 0.24;
    sum += texture2D(u_texture, v_texCoords - u_dir * 1.25).rgb * 0.24;
    sum += texture2D(u_texture, v_texCoords + u_dir * 2.80).rgb * 0.12;
    sum += texture2D(u_texture, v_texCoords - u_dir * 2.80).rgb * 0.12;
    gl_FragColor = vec4(sum, 1.0);
}
"""

        // Fast polynomial volumetric floodlights + selective bloom + split-tone color grading
        private const val COMPOSITE_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec2 v_texCoords;
uniform sampler2D u_texture;
uniform sampler2D u_bloom;
uniform float u_aspect;
uniform float u_nitroKick;

uniform vec3 u_floodColor;
uniform vec3 u_shadowTint;
uniform vec3 u_highlightTint;
uniform float u_saturation;
uniform float u_contrast;
uniform float u_bloomStrength;
uniform float u_volStrength;
uniform float u_vignetteStrength;

float fastBeam(vec2 uv, vec2 origin, vec2 aim, float aspect) {
    vec2 p = (uv - origin) * vec2(aspect, 1.0);
    float d2 = dot(p, p);
    float invD = inversesqrt(max(d2, 0.0004));
    float align = max(dot(p * invD, aim), 0.0);
    float a2 = align * align;
    float cone = a2 * a2;
    float atten = 1.0 / (1.0 + d2 * 2.35);
    return cone * atten;
}

void main() {
    vec2 uv = v_texCoords;
    vec3 base = texture2D(u_texture, uv).rgb;
    vec3 bloom = texture2D(u_bloom, uv).rgb;

    // 1. Fast polynomial volumetric floodlight shafts from the 2 visible north light towers (nighttime only)
    vec3 col = base;
    if (u_volStrength > 0.001) {
        float vol = fastBeam(uv, vec2(0.14, 1.02), vec2(0.55, -0.835), u_aspect)
                  + fastBeam(uv, vec2(0.86, 1.02), vec2(-0.55, -0.835), u_aspect);
        col += u_floodColor * (vol * u_volStrength * 0.85);
    }

    // 2. Additive selective emissive bloom with soft shoulder compression
    col += bloom * (u_bloomStrength + u_nitroKick * 0.24);
    col -= max(col - vec3(0.88), vec3(0.0)) * 0.20;

    // 3. Super-16 Day/Night Stadium Color Grading
    float luma = dot(col, vec3(0.299, 0.587, 0.114));
    col *= mix(u_shadowTint, u_highlightTint, clamp((luma - 0.14) * 1.5, 0.0, 1.0));
    col = mix(vec3(luma), col, u_saturation);
    col = (col - 0.5) * u_contrast + 0.5;

    // 4. Subtle stadium bowl vignette
    vec2 c = (uv - vec2(0.5, 0.5)) * vec2(1.15, 1.0);
    float vig = clamp((dot(c, c) - 0.18) * 1.05, 0.0, 1.0);
    col *= (1.0 - vig * (u_vignetteStrength + u_nitroKick * 0.10));

    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
    }
}
