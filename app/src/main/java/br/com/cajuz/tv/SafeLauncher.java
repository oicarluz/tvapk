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
          .setItems(new String[]{"Selecionar no Android","Selecionar Cajuz via ADB","Restaurar launcher original / recuperação anterior"},(dialog,i)->{
              if(i==0)openHomeSettings(a);
              else if(i==1)new AlertDialog.Builder(a).setTitle("Selecionar Cajuz TV via ADB?")
                  .setMessage("Apenas a preferência HOME será modificada. Se o launcher original não estiver disponível ou houver pacotes desativados por uma versão anterior, a ativação será recusada.")
                  .setNegativeButton("Cancelar",null).setPositiveButton("Continuar",(dd,j)->{HomeMode.request(a,HomeMode.FREE);Toast.makeText(a,"Solicitação iniciada. Autorize a depuração se a TV solicitar.",Toast.LENGTH_LONG).show();}).show();
              else new AlertDialog.Builder(a).setTitle("Voltar ao launcher original")
                  .setItems(new String[]{"Selecionar no Android","Restaurar via ADB"},(dd,j)->{if(j==0)openHomeSettings(a);else new AlertDialog.Builder(a).setTitle("Restaurar launcher original via ADB?").setMessage("A seleção HOME será restaurada. Se uma versão anterior desativou aplicativos, o fluxo legado poderá reativá-los. Listas e favoritos não serão excluídos.").setNegativeButton("Cancelar",null).setPositiveButton("Restaurar",(q,k)->{HomeMode.request(a,HomeMode.ORIGINAL);Toast.makeText(a,"Recuperação solicitada. Confira o launcher após concluir.",Toast.LENGTH_LONG).show();}).show();}).setNegativeButton("Cancelar",null).show();
          }).setNegativeButton("Fechar",null).show();
    }
    static void network(Activity a){
        if(!launchSettings(a,Settings.ACTION_WIFI_SETTINGS)&&!launchSettings(a,Settings.ACTION_WIRELESS_SETTINGS)&&!launchSettings(a,Settings.ACTION_SETTINGS))
            Toast.makeText(a,"Configurações de rede indisponíveis",Toast.LENGTH_SHORT).show();
    }
}