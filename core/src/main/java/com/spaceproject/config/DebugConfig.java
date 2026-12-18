package com.spaceproject.config;

public class DebugConfig extends Config {
    
    public boolean spawnAsteroid;
    public boolean spawnCluster;
    public boolean spawnRegularBodies;
    public boolean spawnPenrose;
    public boolean glassOnly;
    public boolean fpsGraph;
    public boolean drawDebugUI;
    public boolean drawFPS;
    public boolean drawDiagnosticInfo;
    public boolean drawComponentList;
    public boolean drawPos;
    public boolean box2DDebugRender;
    public boolean drawBodies;
    public boolean drawJoints;
    public boolean drawAABBs;
    public boolean drawInactiveBodies;
    public boolean drawVelocities;
    public boolean drawContacts;
    public boolean drawOrbitPath;
    public boolean drawMousePos;
    public boolean drawBeltOutlines;
    public boolean drawBeltTriangles;
    public boolean beltRainbowColors;
    public boolean drawAsteroidGhosts;
    public boolean infiniteFire;
    public boolean invincible;
    public boolean reflectAsteroidColor;
    public boolean discoLaser;
    public boolean sliceLaser;
    public boolean singleSlice;
    public boolean damagePropagation;
    public boolean deathFreezeScreen;
    
    @Override
    public void loadDefault() {
        spawnAsteroid = false;
        spawnCluster = false;
        spawnRegularBodies = false;
        spawnPenrose = false;
        glassOnly = false;
        drawDebugUI = true;
        fpsGraph = false;
        drawFPS = true;
        drawDiagnosticInfo = false;
        drawComponentList = false;
        drawPos = false;
        box2DDebugRender = false;
        drawBodies = true;
        drawJoints = true;
        drawAABBs = false;
        drawInactiveBodies = true;
        drawVelocities = true;
        drawContacts = true;
        drawOrbitPath = false;
        drawMousePos = false;
        drawBeltOutlines = false;
        drawBeltTriangles = false;
        beltRainbowColors = false;
        drawAsteroidGhosts = true;
        invincible = false;
        infiniteFire = false;
        reflectAsteroidColor = false;
        discoLaser = false;
        sliceLaser = false;
        singleSlice = true;
        damagePropagation = false;
        deathFreezeScreen = false;
    }
    
}
