(ns task-c5.core)

(import '[java.util.concurrent CyclicBarrier BrokenBarrierException])

(def eat-attempts (atom 0))

(defn fork [id]
  {:id id,
   :used-counter (ref 0)
   :available (ref true)})

(defn take-forks [left right]
  (loop [] 
    (if (dosync 
          (print (str "try take forks: " (:id left) ", " (:id right) "\n"))
          (ensure (:available left))
          (ensure (:available right))
          (when (and @(:available left) 
                     @(:available right)) 
            (alter (:available left) not) 
            (alter (:available right) not) 
            (alter (:used-counter left) inc) 
            (alter (:used-counter right) inc) 
            true)) 
      true 
      (do 
        (Thread/sleep 10) 
        (recur)))))

(defn release-forks [left right]
  (dosync
    (ensure (:available left))
    (ensure (:available right))
    (alter (:available left) not)
    (alter (:available right) not)
    true))

(defn philosopher [id left-fork right-fork dining-time thinking-time]
  {:id id
   :left-fork left-fork
   :right-fork right-fork
   :dining-time dining-time
   :thinking-time thinking-time})

(defn eat [phil food barrier]
  (when (pos? @food)
    (take-forks (:left-fork phil)
                (:right-fork phil))
    (.await barrier)
    (dosync 
      (swap! eat-attempts inc)
      (Thread/sleep (:dining-time phil))
      (ensure food)
      (alter food dec))
    (release-forks (:left-fork phil)
                   (:right-fork phil))))

(defn dine [phil food barrier]
  (future
    (try
      (while (and (pos? @food) (not (.isBroken barrier)))
        (Thread/sleep (:thinking-time phil))
        (eat phil food barrier))
        (catch BrokenBarrierException _ nil))
    (.reset barrier)))

(defn cyclic-pairs [lst]
  (partition 2 1 (concat lst [(first lst)])))

(defn start-dinner [number init-food dining-time thinking-time barrier-number]
  (reset! eat-attempts 0)
  (let [food (ref init-food)
        forks (mapv fork (range number))
        barrier (CyclicBarrier. barrier-number #(println "arrived barrier. attempts: " @eat-attempts))]
    (->> forks
         (cyclic-pairs)
         (map (fn [[left right]] 
                (philosopher (:id left) left right dining-time thinking-time)))
         (mapv #(dine % food barrier))
         (doall)
         (run! deref))
    (map #(hash-map :id (:id %), :used @(:used-counter %)) forks)))
