// Lecture des notifications (radio/ancs.h) sur PC : g++ -std=c++17 -fsanitize=address,undefined -o ancs esp32/tests/ancs_test.cpp && ./ancs
#include "../radio/ancs.h"
#include <vector>
#include <string>
#include <cassert>
#include <cstdlib>
int main(){
 std::string f[4]={"com.apple.MobileSMS","Zoé Martin","","On se retrouve à 20 h ? 😀 "+std::string(170,'x')};
 AncsEvent e; uint8_t ns[8]={0,2,4,1,0x78,0x56,0x34,0xF2}; assert(AncsEvent::read(ns,8,e)&&e.uid==0xF2345678&&e.wanted()); ns[1]=6; AncsEvent::read(ns,8,e); assert(!e.wanted()); ns[2]=1; AncsEvent::read(ns,8,e); assert(e.wanted()); assert(!AncsEvent::read(ns,7,e)); ns[0]=1;ns[2]=4;AncsEvent::read(ns,8,e);assert(!e.wanted()); ns[0]=0;ns[1]=2;AncsEvent::read(ns,8,e);
 AncsReply r; uint8_t q[24]; int n=r.ask(e.uid,q); assert(n==15); 
 std::vector<uint8_t> d={0,0x78,0x56,0x34,0xF2}; for(int i=0;i<4;i++){d.push_back(i);d.push_back(f[i].size()&255);d.push_back(f[i].size()>>8);for(char c:f[i])d.push_back(c);}
 char l[AncsReply::LINE],l2[AncsReply::LINE]; for(int t=0;t<20000;t++){r.ask(e.uid,q);size_t i=0;bool ok=false;int cap=t%2?20:1+rand()%180;while(i<d.size()){size_t k=1+rand()%cap;if(k>d.size()-i)k=d.size()-i;ok=r.feed(&d[i],k);i+=k;assert(ok==(i==d.size()));}assert(r.line(e,l,sizeof l)>0);if(t)assert(!strcmp(l,l2));strcpy(l2,l);}
 puts(l); r.ask(1,q); r.feed(&d[0],d.size()); assert(r.bad());
 for(int t=0;t<300000;t++){r.ask(e.uid,q);uint8_t x[300];for(auto&c:x)c=rand()%6;memcpy(x,&d[0],5);r.feed(x,300);r.line(e,l,sizeof l);} // n'importe quoi : pas de debordement
 r.ask(e.uid,q); std::vector<uint8_t> m={0,0x78,0x56,0x34,0xF2}; for(int i=0;i<4;i++){m.push_back(i);m.push_back(0xFF);m.push_back(3);for(int k=0;k<1023;k++)m.push_back('A');} assert(r.feed(&m[0],m.size())); assert(r.line(e,l,sizeof l)==0||strlen(l)<1024); printf("max %zu\n",strlen(l));puts("ok");}
