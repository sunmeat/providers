package dev.sunmeat.myapplication;

import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.*;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;
import androidx.room.*;
import java.util.*;

// ======================== ROOM КЛАСИ ========================
@Entity(tableName = "students")
class Student {
    @PrimaryKey(autoGenerate = true)
    public long _id; // для майбутнього контент резолвера з його курсорами бажано поставити саме тип лонг + _ для поля айді
    public String firstName;
    public String lastName;
    public int age;

    public Student(String firstName, String lastName, int age) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.age = age;
    }

    @NonNull
    @Override
    public String toString() {
        return firstName + " " + lastName + ", вік: " + age;
    }
}

@Dao // DAO (Data Access Object) - це інтерфейс, який відповідає за всі операції з базою даних
// для таблиці "students". Room автоматично згенерує реалізацію цього інтерфейсу під час компіляції
interface StudentDao {
    @Insert void insert(Student student);
    @Query("SELECT * FROM students ORDER BY lastName") LiveData<List<Student>> getAllStudents(); // клас з Android Architecture Components,
    // який дозволяє спостерігати за даними і автоматично оновлювати UI, коли вони змінюються
    @Query("DELETE FROM students") void deleteAll();
}

@Database(entities = {Student.class}, version = 1, exportSchema = false)
abstract class AppDatabase extends RoomDatabase {
    abstract StudentDao studentDao();

    private static volatile AppDatabase INSTANCE;
    static AppDatabase getDatabase(final android.content.Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(context.getApplicationContext(),
                            AppDatabase.class, "student_database").build();
                    // Room працює саме з SQLite - це не окрема БД, а зручна надбудова (обгортка) над класичною Android-базою SQLite
                }
            }
        }
        return INSTANCE;
    }
}

class StudentRepository {
    private final StudentDao dao;
    private final LiveData<List<Student>> allStudents;

    StudentRepository(android.app.Application app) {
        AppDatabase db = AppDatabase.getDatabase(app);
        dao = db.studentDao();
        allStudents = dao.getAllStudents();
    }

    LiveData<List<Student>> getAllStudents() { return allStudents; }
    void insert(Student s) { new Thread(() -> dao.insert(s)).start(); }
    void deleteAll() { new Thread(dao::deleteAll).start(); }
}

class StudentAdapter extends RecyclerView.Adapter<StudentAdapter.VH> {
    private List<Student> data = new ArrayList<>();

    void setStudents(List<Student> list) {
        data = list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull android.view.ViewGroup parent, int viewType) {
        android.view.View v = android.view.LayoutInflater.from(parent.getContext())
                .inflate(android.R.layout.simple_list_item_1, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int pos) {
        holder.tv.setText(data.get(pos).toString());
    }

    @Override
    public int getItemCount() { return data.size(); }

    static class VH extends RecyclerView.ViewHolder {
        android.widget.TextView tv;
        VH(android.view.View v) { super(v); tv = v.findViewById(android.R.id.text1); }
    }
}

public class MainActivity extends AppCompatActivity {

    // в ідеалі, звісно, всі ці класи треба рознести по окремим файлам
    public static class StudentViewModel extends AndroidViewModel {
        private final StudentRepository repo;
        private final LiveData<List<Student>> allStudents;

        public StudentViewModel(android.app.Application app) {
            super(app);
            repo = new StudentRepository(app);
            allStudents = repo.getAllStudents();
        }

        public LiveData<List<Student>> getAllStudents() { return allStudents; }
        public void insert(Student s) { repo.insert(s); }
        public void deleteAll() { repo.deleteAll(); }
    }

    private StudentViewModel viewModel;
    private final StudentAdapter adapter = new StudentAdapter();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        EditText etFirstName = findViewById(R.id.etFirstName);
        EditText etLastName  = findViewById(R.id.etLastName);
        EditText etAge       = findViewById(R.id.etAge);
        Button btnAdd        = findViewById(R.id.btnAdd);
        Button btnClear      = findViewById(R.id.btnClear);
        RecyclerView rv      = findViewById(R.id.recyclerView);

        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);

        // отримуємо ViewModel, який має доступ до Application (потрібно для Room)
        // без другого параметра (фабрики) крошиться, бо AndroidViewModel вимагає Application у конструкторі
        viewModel = new ViewModelProvider(
                this,
                ViewModelProvider.AndroidViewModelFactory.getInstance(getApplication())
        ).get(StudentViewModel.class);

        viewModel.getAllStudents().observe(this, adapter::setStudents);

        btnAdd.setOnClickListener(v -> {
            String fn = etFirstName.getText().toString().trim();
            String ln = etLastName.getText().toString().trim();
            String ageStr = etAge.getText().toString().trim();
            if (!fn.isEmpty() && !ln.isEmpty() && !ageStr.isEmpty()) {
                int age = Integer.parseInt(ageStr);
                viewModel.insert(new Student(fn, ln, age));
                etFirstName.setText("");
                etLastName.setText("");
                etAge.setText("");
            }
        });

        btnClear.setOnClickListener(v -> viewModel.deleteAll());
    }
}