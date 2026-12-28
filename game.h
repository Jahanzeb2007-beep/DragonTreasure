#pragma once
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <random>
#include <sstream>
#include <string>
#include <vector>

// Dragon Treasure core: practice coins only. The result never depends on your picks.
struct Game {
  static constexpr int MULT[8] = {45,5,10,5,25,5,15,5};
  static constexpr int PX[8] = {459,715,838,733,478,222,105,215}, PY[8] = {465,555,755,975,1075,940,760,565};
  static constexpr int CHIP[4] = {5000,10000,100000,1000000}, CX[4] = {145,360,585,795};
  std::mt19937 rng{std::random_device{}()};
  long long coins=10000000, bet[8]={}, bots[8]={}, played=0, won=0;
  int chip=0, result=-1, screen=0, page=0; bool settled=false;
  double t=0, botClock=0, noteUntil=0;
  std::string note;
  std::vector<int> last;
  struct Row { std::string name; long long net; };
  std::vector<Row> board;
  std::ostringstream o;
  double clk=0; int oldHi=-1, oldSec=0, oldScreen=0;
  struct Fly { int chip, item; double born; };
  std::vector<Fly> fly;
  void sound(int id){ o<<"S|"<<id<<'\n'; }   // 1 tick, 2 countdown, 3 win, 4 lose

  void fxTable(){
    const float Y=209;
    for(int i=0;i<18;i++){ double a=clk*(0.5+0.04*(i%5))+i*0.349, tw=0.5+0.5*std::sin(clk*4+i);   // sparkles orbiting the dragon
      circle(470+(float)std::cos(a)*(190+i%4*22), Y+750+(float)std::sin(a)*(110+i%3*20), 2+5*(float)tw, ((unsigned)(60+180*tw)<<24)|0xFFE27A); }
    fly.erase(std::remove_if(fly.begin(),fly.end(),[&](const Fly&f){ return clk-f.born>0.45; }),fly.end());
    for(auto&f:fly){ float k=(float)((clk-f.born)/0.45), x=CX[f.chip]+(PX[f.item]-CX[f.chip])*k,
        y=Y+1335+(PY[f.item]-1335)*k-180*std::sin(3.1416f*k);   // coin flies in an arc
      img(11,x-32,y-32,64,64); }
  }
  void fxWin(){
    static const unsigned col[5]={0xFFFFD700,0xFFFF5C8A,0xFF3FA9FF,0xFF2FD3A2,0xFFB368FF};
    for(int i=0;i<60;i++){ double fall=std::fmod(clk*(220+i%7*40)+i*173, 2200.0);   // confetti
      circle((float)((i*157)%1024+25*std::sin(clk*3+i)), (float)fall, 5+i%3*2, col[i%5]); }
  }

  int rnd(int n){ return std::uniform_int_distribution<int>(0,n-1)(rng); }
  long long staked() const { long long s=0; for(auto b:bet) s+=b; return s; }
  static std::string num(long long v){ std::string s=std::to_string(v); for(int i=(int)s.size()-3;i>0;i-=3) s.insert(i,","); return s; }
  static std::string shortNum(long long v){ char b[24]; if(v>=1000000) snprintf(b,24,"%.4gM",v/1000000.0); else if(v<1000) snprintf(b,24,"%lld",v); else snprintf(b,24,"%.4gK",v/1000.0); return b; }

  void update(double dt){
    t+=dt; clk+=dt; botClock+=dt;
    if(t<15 && botClock>0.6){ botClock=0; bots[rnd(8)]+=CHIP[rnd(3)]; }
    if(t>=15 && result<0){ std::vector<double> w; for(int m:MULT) w.push_back(1.0/m);
      result=std::discrete_distribution<int>(w.begin(),w.end())(rng); }
    if(t>=18 && !settled) settle();
    if(t>=24) newRound();
  }
  void settle(){
    settled=true; played=staked(); won=bet[result]*MULT[result]; coins+=won-played;
    last.insert(last.begin(),result); if(last.size()>6) last.pop_back();
    board.clear();
    for(int i=0;i<127;i++){ int p=rnd(8); long long a=CHIP[rnd(3)];
      board.push_back({"Player "+std::to_string(i+2)+" (bot)", p==result? a*MULT[p] : -a}); }
    if(played>0) board.push_back({"You", won>0? won : -played});
    std::stable_sort(board.begin(),board.end(),[](const Row&a,const Row&b){return a.net>b.net;});
    screen=1;
  }
  void newRound(){
    t=0; result=-1; settled=false; if(screen==1) screen=0;
    for(int i=0;i<8;i++) bet[i]=bots[i]=0;
    if(coins<CHIP[0]) coins=10000000;
  }

  // draw commands: B image,x,y,w,h | C x,y,r,color | R x,y,r,width,color | T x,y,size,color,text
  void img(int id,float x,float y,float w,float h){ o<<"B|"<<id<<'|'<<x<<'|'<<y<<'|'<<w<<'|'<<h<<'\n'; }
  void circle(float x,float y,float r,unsigned c){ o<<"C|"<<x<<'|'<<y<<'|'<<r<<'|'<<(int)c<<'\n'; }
  void ring(float x,float y,float r,float w,unsigned c){ o<<"R|"<<x<<'|'<<y<<'|'<<r<<'|'<<w<<'|'<<(int)c<<'\n'; }
  void text(float x,float y,float s,unsigned c,const std::string& v){ o<<"T|"<<x<<'|'<<y<<'|'<<s<<'|'<<(int)c<<'|'<<v<<'\n'; }

  // small layered "3D" coin
  void coin(float x,float y,int i,bool on){
    if(on){ y-=16; circle(x,y,70,0x66FFE27A); }
    img(11,x-58,y-58,116,116);
    text(x,y+66,32,on?0xFFFFE24A:0xFFFFFFFF,shortNum(CHIP[i]));
  }

  std::string frame(){
    o.str("");
    if(screen==1){ winners(); if(won>0) fxWin(); if(oldScreen!=1) sound(won>0?3:4); }
    else if(screen==2) players();
    else { table(); fxTable();
      int sec=t<15? (int)std::ceil(15-t) : 0; if(sec!=oldSec && sec>0 && sec<=3) sound(2); oldSec=sec; }
    oldScreen=screen;
    return o.str();
  }
  void table(){
    const float Y=209; img(0,0,0,941,2091);
    text(204,Y+217,32,0xFFFFD700,num(settled?coins:coins-staked()));
    text(512,Y+217,32,0xFFFFB6C1,num(settled?played:staked()));
    text(813,Y+217,32,0xFF90EE90,num(won));
    text(551,Y+322,t>10&&t<15? 44+14*(float)std::fabs(std::sin(t*3.1416)) : 44,0xFFFFD700,t<15? std::to_string((int)std::ceil(15-t))+"s" : "GO");
    int hi=-1;
    if(result>=0){ double k=std::min((t-15)/2.5,1.0); hi=(int)((24+result)*(1-std::pow(1-k,3)))%8; }
    if(hi!=oldHi && hi>=0) sound(1);
    oldHi=hi;
    for(int i=0;i<8;i++){ float x=PX[i], y=Y+PY[i];
      if(i==hi){ circle(x,y,92,0x44FFE066); ring(x,y,86+5*std::sin(t*10),8,0xFFFFE24A); }
      if(bots[i]) { const int LY[8]={538,641,844,1057,1147,1057,844,650}; text(x,Y+LY[i],22,0xFF9FE8FF,"bots "+shortNum(bots[i])); }
      if(bet[i]){ circle(x+74,y-18,34,0xFFFFD700); circle(x+74,y-18,29,0xFF1E0F32); text(x+74,y-18,23,0xFFFFFFFF,shortNum(bet[i])); }
    }
    for(int i=0;i<4;i++) coin(CX[i],Y+1335,i,i==chip);
    if(clk<noteUntil) text(470,Y+395,32,0xFFFFE24A,note);
    for(int i=0;i<(int)last.size();i++) img(3+last[i],190+i*115,Y+1462,84,84);
  }
  void winners(){
    const float Y=370; img(1,0,0,1024,2276);
    const int X[3]={515,231,802}, NY[3]={573,595,595}, AY[3]={637,652,652}, RY[4]={778,887,994,1098};
    auto sign=[](long long v){ return v>0? "+"+num(v) : "Lost "+num(-v); };
    for(int i=0;i<3;i++){ text(X[i],Y+NY[i],24,0xFF3C143C,board[i].name); text(X[i]+25,Y+AY[i],30,0xFFFFFFFF,sign(board[i].net)); }
    for(int i=0;i<4;i++){ text(480,Y+RY[i],30,0xFFFFFFFF,board[i+3].name); text(750,Y+RY[i],32,0xFFFFD700,sign(board[i+3].net)); }
    int rank=0; for(size_t i=0;i<board.size();i++) if(board[i].name=="You") rank=i+1;
    text(512,Y+1283,52,0xFFFFD700,rank? "You are No. "+std::to_string(rank) : "You did not play");
    if(rank) text(512,Y+1335,30,0xFFFFFFFF,"Played "+num(played)+(won? "  Won "+num(won) : "  Lost"));
    text(540,Y+1443,26,0xFFFFFFFF,"Other players are computer bots");
    // round report
    int mine=0, top=0; for(int i=1;i<8;i++){ if(bet[i]>bet[mine]) mine=i; if(bots[i]>bots[top]) top=i; }
    text(512,Y+1590,30,0xFFFFE24A,"ROUND REPORT: winner "+std::to_string(MULT[result])+"x");
    img(3+result,470,Y+1620,84,84);
    if(bet[mine]){ text(250,Y+1640,26,0xFFFFFFFF,"Your top pick"); img(3+mine,208,Y+1668,84,84); }
    text(780,Y+1640,26,0xFF9FE8FF,"Bots' top pick"); img(3+top,738,Y+1668,84,84);
  }
  void players(){
    const float Y=700; img(2,0,0,1213,2696);
    const int RY[8]={421,517,605,693,780,866,951,1034};
    for(int i=0;i<8;i++){ int n=page*8+i; text(625,Y+RY[i],28,0xFFFFFFFF,n==0?"You":std::to_string(n+1)+". Player "+std::to_string(n+1)+" (bot)"); }
    text(820,Y+311,34,0xFFFFD700,"128"); text(414,Y+1144,46,0xFFFFD700,"128");
    text(606,Y+1245,28,0xFFFFFFFF,"Tap list for more ("+std::to_string(page+1)+"/16)");
  }

  // returns 1 = beep, 2 = exit
  int touch(float x,float y){
    auto near=[&](float cx,float cy,float r){ return (x-cx)*(x-cx)+(y-cy)*(y-cy)<r*r; };
    if(screen==1){ if(near(955,370+180,80)) screen=0; return 0; }
    if(screen==2){ y-=700; if(near(1045,222,80)) screen=0; else if(y>390&&y<1070) page=(page+1)%16; return 0; }
    y-=209;
    if(x<180&&y>20&&y<130) return 2;
    if(x>760&&y>20&&y<130){ screen=2; page=0; return 0; }
    for(int i=0;i<4;i++) if(near(CX[i],1335,80)){ chip=i; return 1; }
    for(int i=0;i<8;i++) if(near(PX[i],PY[i],90)){
      if(t>=15) note="Betting closed, wait for next round";
      else if(coins-staked()<CHIP[chip]) note="Not enough Ruby, pick a smaller bet";
      else { bet[i]+=CHIP[chip]; fly.push_back({chip,i,clk}); note="+"+shortNum(CHIP[chip])+" Ruby placed"; noteUntil=clk+1.5; return 1; }
      noteUntil=clk+1.5; return 0; }
    return 0;
  }
};
