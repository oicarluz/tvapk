package br.com.cajuz.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.widget.Toast;

/** User-controlled HOME selection. No package disabling, no background takeover. */
final class SafeLauncher {
    private SafeLauncher(){}
    static boolean isDefault(Activity a){
        try{
            ResolveInfo r=a.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
            return r!=null&&r.activityInfo!=null&&a.getPackageName().equals(r.activityInfo.packageName);
        }catch(RuntimeException e){return false;}
    }
    static boolean launchSettings(Activity a,String action){
        try{a.startActivity(new Intent(action));return true;}catch(RuntimeException e){return false;}
    }
    static void openHomeSettings(Activity a){
        if(!launchSettings(a,Settings.ACTION_HOME_SETTINGS)&&!launchSettings(a,Settings.ACTION_SETTINGS))
            Toast.makeText(a,"Seleção de launcher indisponível neste firmware",Toast.LENGTH_LONG).show();
    }
    static void choose(Activity a){
        new AlertDialog.Builder(a).setTitle(isDefault(a)?"Cajuz TV é o launcher padrão":"Aplicativo inicial")
          .setMessage("Escolha o launcher nas configurações do Android. O Cajuz não desativa o launcher original. Se a TV não oferecer essa opção, use o modo ADB seguro apenas após autorizar a depuração.")
          .setItems(new String[]{"Selecionar no Android","Selecionar Cajuz via ADB","Restaurar launcher original / recuperação anterior"},(dialog,i)->{
              if(i==0)openHomeSettings(a);
              else if(i==1)new AlertDialog.Builder(a).setTitle("Selecionar Cajuz TV via ADB?")
                  .setMessage("Apenas a preferência HOME será modificada. Se o launcher original não estiver disponível ou houver pacotes desativados por uma versão anterior, a ativação será recusada.")
                  .setNegativeButton("Cancelar",null).setPositiveButton("Continuar",(dd,j)->{HomeMode.request(a,HomeMode.FREE);Toast.makeText(a,"Solicitação iniciada. Autorize a depuração se a TV solicitar.",Toast.LENGTH_LONG).show();}).show();
              else new AlertDialog.Builder(a).setTitle("Voltar ao launcher original")
                  .setMessage("Use a seleção do Android para instalações novas. Se uma versão anterior desativou aplicativos, a recuperação legada pode reativá-los com ADB. Nenhuma lista IPTV será excluída.")
                  .setItems(new String[]{"Selecionar no Android","Recuperar alterações antigas via ADB"},(dd,j)->{if(j==0)openHomeSettings(a);else{HomeMode.request(a,HomeMode.ORIGINAL);Toast.makeText(a,"Recuperação solicitada. Confira o launcher após concluir.",Toast.LENGTH_LONG).show();}}).setNegativeButton("Cancelar",null).show();
          }).setNegativeButton("Fechar",null).show();
    }
    static void network(Activity a){
        if(!launchSettings(a,Settings.ACTION_WIFI_SETTINGS)&&!launchSettings(a,Settings.ACTION_WIRELESS_SETTINGS)&&!launchSettings(a,Settings.ACTION_SETTINGS))
            Toast.makeText(a,"Configurações de rede indisponíveis",Toast.LENGTH_SHORT).show();
    }
}